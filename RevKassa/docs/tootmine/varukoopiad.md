# Varukoopiad ja taastamine (B21)

## Kuidas see töötab

Igal ööl kell 3:30 (Tallinna aeg) käivitab `revkassa-backup.timer` skripti `deploy/backup/revkassa-backup.sh`:

1. `pg_dump` kogu andmebaasist;
2. **taastamise kontroll**: koopia taastatakse ajutisse andmebaasi ja kontrollitakse, et iga liikme saldo võrdub
   tema pearaamatu ridade summaga ja iga toote laoseis liikumiste summaga; ajutine baas kustutatakse;
3. krüpteerimine `age`-ga **avaliku võtmega** — privaatvõtit serveris pole, nii et serverisse sissemurdja ega R2-st
   faili saaja ei saa koopiat lugeda;
4. 14 päeva koopiaid serveris (`/var/backups/revkassa`), lisaks koopia Cloudflare R2-sse;
5. ebaõnnestumisel e-kiri aadressile `REVKASSA_BACKUP_ALERT_TO` (rakenduse SMTP kaudu).

Krüpteerimata koopia on ainult töö ajal kaustas `/var/backups/revkassa/.work` (ainult `postgres` näeb) ja
kustutatakse ka vea korral.

**Koopias pole**: sisselogimise sessioone (mälus) ega saladusi (`/etc/revkassa/*.env`, rclone ja age failid).
Hoia saladuste koopia paroolihalduris.

## Seadistamine (üks kord)

### Võtmed — oma arvutis, mitte serveris

```bash
age-keygen -o revkassa-backup-key.txt
```

- Fail `revkassa-backup-key.txt` on **privaatvõti**: ilma selleta ei saa ühtegi koopiat taastada. Hoia see
  paroolihalduris ja teine koopia väljaspool arvutit (nt USB pulk seifis). Serverisse seda **ei** panda.
- Faili rida `# public key: age1...` on avalik võti. Soovi korral tee võtmepaar ka teisele juhatuse liikmele —
  mõlemad avalikud võtmed järjest samasse faili, siis saab kumbki taastada.

Serveris:
```bash
echo "age1..." | sudo tee /etc/revkassa/backup/age-recipients.txt
sudo chown root:postgres /etc/revkassa/backup/age-recipients.txt && sudo chmod 640 /etc/revkassa/backup/age-recipients.txt
```

### Cloudflare R2

1. Cloudflare'i dashboard → R2 → loo bucket `revkassa-backups`.
2. Bucketi seadetes **elutsükli reegel**: kustuta objektid 90 päeva pärast (R2 on tasuta 10 GB-ni; see rakendus jääb
   sellest kaugele alla).
3. Soovi korral **bucket lock** (säilitusreegel, nt 30 päeva): siis ei saa ka serverisse sissemurdja koopiaid
   kustutada.
4. R2 → Manage API tokens → token õigusega **Object Read & Write ainult sellele bucketile**.
5. `deploy/backup/rclone.conf.example` → `/etc/revkassa/backup/rclone.conf`, täida võtmed ja konto id:
   ```bash
   sudo chown root:postgres /etc/revkassa/backup/rclone.conf && sudo chmod 640 /etc/revkassa/backup/rclone.conf
   ```

### Skript ja ajastus

```bash
sudo install -o root -g root -m 755 deploy/backup/revkassa-backup.sh /opt/revkassa/backup/
# deploy/backup/backup.env.example → /etc/revkassa/backup.env, täida, siis:
sudo chown root:root /etc/revkassa/backup.env && sudo chmod 600 /etc/revkassa/backup.env
sudo install -m 644 deploy/revkassa-backup.service deploy/revkassa-backup.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now revkassa-backup.timer
sudo systemctl start revkassa-backup          # esimene koopia kohe
journalctl -u revkassa-backup -n 20 --no-pager
```

Edukas töö lõpeb reaga `OK: /var/backups/revkassa/revkassa-<kuupäev>.dump.age`; kontrolli, et sama fail on ka R2-s.
Järgmised ajad: `systemctl list-timers revkassa-backup.timer`.

## Taastamine

Kui server või andmebaas on kadunud:

1. Uus server [paigaldus.md](paigaldus.md) sammude 1–4 järgi, **aga ilma `2_create.sql`-ita** (tühi andmebaas).
2. Võta värskeim koopia R2-st (dashboardist või `rclone copy r2:revkassa-backups/db/<fail> .`).
3. Dekrüpteeri **oma arvutis** (privaatvõti ei lähe serverisse) ja vii dekrüpteeritud fail serverisse:
   ```bash
   age --decrypt --identity revkassa-backup-key.txt -o revkassa.dump revkassa-<kuupäev>.dump.age
   ```
4. Serveris:
   ```bash
   pg_restore --no-owner --role=revkassa --exit-on-error \
       --dbname="host=localhost dbname=revkassa user=revkassa" revkassa.dump
   shred -u revkassa.dump
   ```
5. Jätka paigaldust sammust 5 (jar, saladused paroolihaldurist, teenus, tunnel, varukoopiad).

Koopias on andmed kuni öö kella 3:30-ni; hilisemad ostud ja maksed tuleb käsitsi uuesti sisestada.

## Kord kvartalis: taastamise proov

Öine kontroll näitab, et koopia on terve, aga mitte seda, et **privaatvõti** on alles ja töötab. Kord kvartalis:
võta värskeim koopia R2-st, dekrüpteeri oma arvutis ja taasta see arenduse PostgreSQL-i eraldi andmebaasi
(`createdb revkassa_proov` → `pg_restore --no-owner -d revkassa_proov revkassa.dump`), vaata, et liikmed ja saldod on
olemas, ning kustuta proovibaas ja dekrüpteeritud fail.
