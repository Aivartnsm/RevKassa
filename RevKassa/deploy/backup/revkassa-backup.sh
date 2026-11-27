#!/usr/bin/env bash
# RevKassa nightly database backup (B21). Started by revkassa-backup.timer as the postgres OS user.
#
#   1. pg_dump of the live database (custom format)
#   2. restore check: the dump is restored into a scratch database and the ledger invariants are checked
#      (balance = sum of the member's ledger rows, stock = sum of stock movements)
#   3. encrypted with age for the admin's public key (the private key is never on this server)
#   4. kept here for KEEP_DAYS days and copied to Cloudflare R2
#   On any failure an email goes to REVKASSA_BACKUP_ALERT_TO through the app's SMTP settings, and the service fails
#   (visible in `systemctl status revkassa-backup`). The unencrypted dump never leaves the work directory and is
#   deleted at the end, also after a failure.
#
# Settings (environment; systemd reads /etc/revkassa/revkassa.env and /etc/revkassa/backup.env):
#   REVKASSA_BACKUP_R2_TARGET   rclone remote:bucket/path, e.g. r2:revkassa-backups/db (required unless dry run)
#   REVKASSA_BACKUP_ALERT_TO    email address for failures
#   REVKASSA_BACKUP_KEEP_DAYS   default 14
#   REVKASSA_BACKUP_DIR         default /var/backups/revkassa
#   REVKASSA_BACKUP_UPLOAD      r2 (default) or dry-run (local testing: no upload)
#   REVKASSA_DB_NAME            default revkassa; connection via the usual PG* variables (default: local socket)
#   REVKASSA_AGE_RECIPIENTS     default /etc/revkassa/backup/age-recipients.txt
#   REVKASSA_RCLONE_CONFIG      default /etc/revkassa/backup/rclone.conf
#   REVKASSA_AGE_BIN            default age
set -Eeuo pipefail
umask 077

DB_NAME="${REVKASSA_DB_NAME:-revkassa}"
CHECK_DB="${DB_NAME}_restore_check"
BACKUP_DIR="${REVKASSA_BACKUP_DIR:-/var/backups/revkassa}"
KEEP_DAYS="${REVKASSA_BACKUP_KEEP_DAYS:-14}"
UPLOAD="${REVKASSA_BACKUP_UPLOAD:-r2}"
R2_TARGET="${REVKASSA_BACKUP_R2_TARGET:-}"
AGE_RECIPIENTS="${REVKASSA_AGE_RECIPIENTS:-/etc/revkassa/backup/age-recipients.txt}"
RCLONE_CONFIG_FILE="${REVKASSA_RCLONE_CONFIG:-/etc/revkassa/backup/rclone.conf}"
AGE_BIN="${REVKASSA_AGE_BIN:-age}"

STAMP="$(date +%Y-%m-%d_%H%M)"
WORK_DIR="${BACKUP_DIR}/.work"
PLAIN_DUMP="${WORK_DIR}/${DB_NAME}-${STAMP}.dump"
ENCRYPTED="${BACKUP_DIR}/${DB_NAME}-${STAMP}.dump.age"
STEP="start"

log() {
    echo "[revkassa-backup] $*"
}

main() {
    check_settings
    mkdir -p "$WORK_DIR"
    STEP="dump"; dump_database
    STEP="restore check"; check_restore
    STEP="encrypt"; encrypt_dump
    STEP="prune"; prune_old_backups
    STEP="upload"; upload_backup
    log "OK: ${ENCRYPTED} ($(du -h "$ENCRYPTED" | cut -f1))"
}

check_settings() {
    [[ -s "$AGE_RECIPIENTS" ]] || fail_now "age recipients file missing or empty: $AGE_RECIPIENTS"
    command -v "$AGE_BIN" >/dev/null || fail_now "age not installed"
    if [[ "$UPLOAD" == "r2" ]]; then
        [[ -n "$R2_TARGET" ]] || fail_now "REVKASSA_BACKUP_R2_TARGET is not set"
        command -v rclone >/dev/null || fail_now "rclone not installed"
    fi
}

dump_database() {
    pg_dump --format=custom --no-owner --dbname="$DB_NAME" --file="$PLAIN_DUMP"
}

# Restores the dump into a scratch database and checks the ledger invariants (DB-MODEL.md)
check_restore() {
    dropdb --if-exists "$CHECK_DB"
    createdb "$CHECK_DB"
    pg_restore --no-owner --exit-on-error --dbname="$CHECK_DB" "$PLAIN_DUMP"
    local members balance_mismatches stock_mismatches
    members="$(query "select count(*) from member")"
    balance_mismatches="$(query "select count(*) from member m where m.balance_cents <>
        coalesce((select sum(e.amount_cents) from account_entry e where e.member_id = m.id), 0)")"
    stock_mismatches="$(query "select count(*) from product p where p.stock_qty <>
        coalesce((select sum(s.quantity_delta) from stock_movement s where s.product_id = p.id), 0)")"
    dropdb "$CHECK_DB"
    [[ "$members" -ge 1 ]] || fail_now "restored database has no members"
    [[ "$balance_mismatches" -eq 0 ]] || fail_now "${balance_mismatches} member balances differ from their ledger rows"
    [[ "$stock_mismatches" -eq 0 ]] || fail_now "${stock_mismatches} product stocks differ from their movements"
    log "restore check passed: ${members} members, ledger and stock consistent"
}

query() {
    psql --no-psqlrc --quiet --tuples-only --no-align --dbname="$CHECK_DB" --command="$1"
}

encrypt_dump() {
    "$AGE_BIN" --encrypt --recipients-file "$AGE_RECIPIENTS" --output "${ENCRYPTED}.part" "$PLAIN_DUMP"
    mv "${ENCRYPTED}.part" "$ENCRYPTED"
    rm -f "$PLAIN_DUMP"
}

prune_old_backups() {
    find "$BACKUP_DIR" -maxdepth 1 -name "${DB_NAME}-*.dump.age" -mtime +"$KEEP_DAYS" -print -delete
}

# Old copies in R2 are removed by the bucket's lifecycle rule, not by this script
upload_backup() {
    if [[ "$UPLOAD" == "dry-run" ]]; then
        log "dry run: would copy $(basename "$ENCRYPTED") to ${R2_TARGET:-<R2 target>}"
        return
    fi
    rclone copy --config "$RCLONE_CONFIG_FILE" --s3-no-check-bucket "$ENCRYPTED" "$R2_TARGET"
}

# An explicit exit does not run the ERR trap: alert here
fail_now() {
    echo "[revkassa-backup] $1" >&2
    on_error
    trap - ERR
    exit 1
}

# The step that failed and the host; never a password or data
send_alert() {
    local to="${REVKASSA_BACKUP_ALERT_TO:-}" host="${SPRING_MAIL_HOST:-}"
    if [[ -z "$to" || -z "$host" ]]; then
        log "no alert sent: REVKASSA_BACKUP_ALERT_TO or SPRING_MAIL_HOST not set"
        return
    fi
    local from_address port scheme
    from_address="$(sed -E 's/.*<([^>]+)>.*/\1/' <<<"${REVKASSA_MAIL_FROM:-$SPRING_MAIL_USERNAME}")"
    port="${SPRING_MAIL_PORT:-587}"
    scheme="smtp"
    [[ "$port" == "465" ]] && scheme="smtps"
    printf 'From: %s\r\nTo: %s\r\nSubject: RevKassa backup FAILED (%s)\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n%s\r\n' \
        "${REVKASSA_MAIL_FROM:-$from_address}" "$to" "$STEP" \
        "RevKassa varukoopia ebaonnestus serveris $(hostname) sammul \"${STEP}\" ($(date '+%d.%m.%Y %H:%M')). Vaata: journalctl -u revkassa-backup" \
        | curl --silent --show-error --ssl-reqd --url "${scheme}://${host}:${port}" \
            --user "${SPRING_MAIL_USERNAME:-}:${SPRING_MAIL_PASSWORD:-}" \
            --mail-from "$from_address" --mail-rcpt "$to" --upload-file - \
        || log "alert email could not be sent"
}

on_error() {
    log "FAILED at step: ${STEP}"
    send_alert
}

cleanup() {
    rm -f "$PLAIN_DUMP" "${ENCRYPTED}.part"
    dropdb --if-exists "$CHECK_DB" 2>/dev/null || true
}

trap on_error ERR
trap cleanup EXIT

main "$@"
