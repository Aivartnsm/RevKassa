package ee.revkassa.service;

import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.mail.MailMessage;
import ee.revkassa.infrastructure.mail.MailTemplates;
import ee.revkassa.infrastructure.mail.Mailer;
import ee.revkassa.infrastructure.security.PasswordService;
import ee.revkassa.infrastructure.security.TokenService;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.passwordtoken.PasswordToken;
import ee.revkassa.persistence.passwordtoken.PasswordTokenPurposeEnum;
import ee.revkassa.persistence.passwordtoken.PasswordTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * One-time links for setting a password: INVITE (new account, 7 days) and RESET ("Forgot password?", 1 hour).
 * The link holds a random token; the database keeps only its SHA-256 hash. A member has at most one open link:
 * sending a new one or using one closes all others. Tokens and passwords are never logged.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordLinkService {

    private static final String SET_PASSWORD_PATH = "/set-password?token=";

    private final TokenService tokenService;
    private final PasswordService passwordService;
    private final PasswordTokenRepository passwordTokenRepository;
    private final Mailer mailer;
    private final MailTemplates mailTemplates;
    private final RevkassaProperties properties;
    private final AuditLogService auditLogService;
    private final Clock clock;

    /**
     * Saves the link and sends it by email in one transaction: if the mail server fails, nothing is saved and
     * the member's previous link still works.
     *
     * @param createdBy the admin who sends an invite, null when the member asked for a reset
     * @throws ForbiddenException when the member has no email address
     * @throws ee.revkassa.infrastructure.mail.MailSendFailedException when the email could not be sent
     */
    @Transactional
    public void send(Member member, PasswordTokenPurposeEnum purpose, Member createdBy) {
        if (member.getEmail() == null) {
            throw new ForbiddenException(Error.EMAIL_MISSING);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        closeOpenLinks(member, now);
        String token = tokenService.createToken();
        passwordTokenRepository.save(createPasswordToken(member, purpose, createdBy, token, now));
        mailer.send(createEmail(member, purpose, token));
        // A reset is asked for without logging in, so who asked is not known
        auditLogService.record(createdBy != null ? createdBy.getId() : null, AuditEntry.of(AuditActionEnum.PASSWORD_LINK_SENT)
                .member(member).details(purpose == PasswordTokenPurposeEnum.INVITE ? "kutse" : "parooli lähtestamine"));
        log.info("Password link sent: memberId={}, purpose={}, createdBy={}",
                member.getId(), purpose, createdBy != null ? createdBy.getId() : null);
    }

    /**
     * Does not log in: the member logs in with the new password afterwards.
     */
    @Transactional
    public void setPassword(String token, String newPassword) {
        PasswordToken passwordToken = getValidPasswordToken(token);
        Member member = passwordToken.getMember();
        member.setPasswordHash(passwordService.encode(newPassword));
        closeOpenLinks(member, OffsetDateTime.now(clock));
        auditLogService.record(member.getId(), AuditEntry.of(AuditActionEnum.PASSWORD_SET).member(member)
                .details(passwordToken.getPurpose() == PasswordTokenPurposeEnum.INVITE ? "kutse lingiga" : "lähtestamise lingiga"));
        log.info("Password set with link: memberId={}, purpose={}", member.getId(), passwordToken.getPurpose());
    }

    /**
     * Closes the member's open links, e.g. when the admin changes the email address they were sent to.
     */
    @Transactional
    public void cancelOpenLinks(Member member) {
        closeOpenLinks(member, OffsetDateTime.now(clock));
    }

    private void closeOpenLinks(Member member, OffsetDateTime now) {
        passwordTokenRepository.findAllOpenByMemberId(member.getId())
                .forEach(openToken -> openToken.setUsedAt(now));
    }

    private PasswordToken createPasswordToken(Member member, PasswordTokenPurposeEnum purpose, Member createdBy,
                                              String token, OffsetDateTime now) {
        PasswordToken passwordToken = new PasswordToken();
        passwordToken.setMember(member);
        passwordToken.setTokenHash(tokenService.hash(token));
        passwordToken.setPurpose(purpose);
        passwordToken.setExpiresAt(now.plus(purpose.getValidity()));
        passwordToken.setCreatedBy(createdBy);
        passwordToken.setCreatedAt(now);
        return passwordToken;
    }

    private MailMessage createEmail(Member member, PasswordTokenPurposeEnum purpose, String token) {
        Map<String, Object> variables = Map.of("name", member.getDisplayName(), "link", createLink(token));
        return switch (purpose) {
            case INVITE -> mailTemplates.render(member.getEmail(), "RevKassa: määra oma parool", "password-invite", variables);
            case RESET -> mailTemplates.render(member.getEmail(), "RevKassa: parooli lähtestamine", "password-reset", variables);
        };
    }

    private String createLink(String token) {
        String appUrl = properties.appUrl().replaceAll("/+$", "");
        return appUrl + SET_PASSWORD_PATH + token;
    }

    // Unknown, used and expired links and inactive members all get the same answer
    private PasswordToken getValidPasswordToken(String token) {
        PasswordToken passwordToken = passwordTokenRepository.findForUpdateByTokenHash(tokenService.hash(token))
                .orElseThrow(() -> invalidLink("unknown", null));
        if (passwordToken.getUsedAt() != null) {
            throw invalidLink("used", passwordToken);
        }
        if (!passwordToken.getExpiresAt().isAfter(OffsetDateTime.now(clock))) {
            throw invalidLink("expired", passwordToken);
        }
        if (!passwordToken.getMember().getActive()) {
            throw invalidLink("member not active", passwordToken);
        }
        return passwordToken;
    }

    private static ForbiddenException invalidLink(String reason, PasswordToken passwordToken) {
        log.warn("Password link refused: reason={}, tokenId={}", reason, passwordToken != null ? passwordToken.getId() : null);
        return new ForbiddenException(Error.PASSWORD_LINK_INVALID);
    }
}
