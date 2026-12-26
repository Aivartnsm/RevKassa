package ee.revkassa.service;

import ee.revkassa.controller.admin.log.dto.AuditLogPageDto;
import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.persistence.auditlog.AuditCategoryEnum;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.auditlog.AuditLogMapper;
import ee.revkassa.persistence.auditlog.AuditLogRepository;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;

/**
 * The activity log: who did what with what, for the admin's "Logid" page. A change is logged in the change's own
 * transaction, so a change that fails leaves no line. A failed login is logged in a transaction of its own, because it
 * ends in an error that rolls everything else back. Never give it PINs, passwords or tokens.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    public static final int PAGE_SIZE = 50;

    // An open end of the date range: before the log existed / far after now
    private static final OffsetDateTime EARLIEST = OffsetDateTime.parse("2000-01-01T00:00:00Z");
    private static final OffsetDateTime LATEST = OffsetDateTime.parse("9999-01-01T00:00:00Z");

    private final AuditLogRepository auditLogRepository;
    private final AuditLogMapper auditLogMapper;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final Clock clock;

    /**
     * @param actorId who did it; null = the system (e.g. the monthly fee job). How they are logged in is taken from
     *                the current session.
     */
    @Transactional
    public void record(Long actorId, AuditEntry entry) {
        record(actorId, currentLoginMethod(actorId), entry);
    }

    // A login or logout: the session is being started or ended, so the login method is given
    @Transactional
    public void record(Long actorId, LoginMethodEnum loginMethod, AuditEntry entry) {
        save(actorId == null ? null : getValidMemberBy(actorId), loginMethod, entry);
    }

    /**
     * Nobody is known as the actor (a wrong PIN or password): the account tried, if any, is the target.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedLogin(LoginMethodEnum loginMethod, AuditEntry entry) {
        save(null, loginMethod, entry);
    }

    /**
     * @param from  first day included, club time; null = from the start
     * @param to    last day included; null = until now
     * @param cityId only what was done in that city; null = everything, also what belongs to no city
     * @param search part of a name or the details, any case; null or blank = no search
     */
    @Transactional(readOnly = true)
    public AuditLogPageDto getLogs(LocalDate from, LocalDate to, Long cityId, Long actorId, AuditCategoryEnum category,
                                   String search, int page) {
        validateDateRange(from, to);
        if (cityId != null) {
            cityResolver.getValidCityBy(cityId);
        }
        String pattern = toLikePattern(search);
        Slice<AuditLog> logs = auditLogRepository.findNewestFirst(
                from == null ? EARLIEST : startOf(from), to == null ? LATEST : startOf(to.plusDays(1)),
                cityId != null, cityId, actorId != null, actorId, category != null, category, pattern != null, pattern,
                PageRequest.of(page, PAGE_SIZE));
        return new AuditLogPageDto(auditLogMapper.toAuditLogDtos(logs.getContent()), page, logs.hasNext());
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // How the actor is logged in now; null for the system and for work done outside a request
    private static LoginMethodEnum currentLoginMethod(Long actorId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (actorId == null || authentication == null
                || !(authentication.getPrincipal() instanceof MemberPrincipal principal)
                || !actorId.equals(principal.memberId())) {
            return null;
        }
        return principal.loginMethod();
    }

    private void save(Member actor, LoginMethodEnum loginMethod, AuditEntry entry) {
        AuditLog log = new AuditLog();
        log.setCreatedAt(OffsetDateTime.now(clock));
        log.setActor(actor);
        log.setActorName(actor == null ? null : actor.getDisplayName());
        log.setLoginMethod(loginMethod);
        log.setCategory(entry.getAction().getCategory());
        log.setAction(entry.getAction());
        log.setTargetType(entry.getTargetType());
        log.setTargetId(entry.getTargetId());
        log.setTargetName(entry.getTargetName());
        log.setDetails(entry.getDetails());
        log.setCity(entry.getCity());
        auditLogRepository.save(log);
    }

    private static void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException(Error.DATE_RANGE_INVALID);
        }
    }

    private static OffsetDateTime startOf(LocalDate day) {
        return day.atStartOfDay(ClockConfig.APP_ZONE).toOffsetDateTime();
    }

    // The search is text, not a pattern: %, _ and \ typed by the admin match themselves
    private static String toLikePattern(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String escaped = search.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
