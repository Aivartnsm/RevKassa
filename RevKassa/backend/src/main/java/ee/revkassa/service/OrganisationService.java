package ee.revkassa.service;

import ee.revkassa.controller.admin.organisation.dto.OrganisationDto;
import ee.revkassa.controller.admin.organisation.dto.OrganisationUpdateRequestDto;
import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.mail.MailMessage;
import ee.revkassa.infrastructure.mail.MailTemplates;
import ee.revkassa.infrastructure.mail.MailSendFailedException;
import ee.revkassa.infrastructure.mail.Mailer;
import ee.revkassa.infrastructure.validation.Iban;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.organisation.OrganisationMapper;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;

/**
 * The payee name and IBAN that members transfer to (B15) and invoices show (B26). An admin sets them. Because a changed
 * IBAN sends members' money elsewhere, every IBAN change is emailed to all active admins, so a change nobody meant to
 * make is noticed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrganisationService {

    private static final DateTimeFormatter EMAIL_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final String NO_IBAN = "(puudus)";

    private final OrganisationRepository organisationRepository;
    private final OrganisationMapper organisationMapper;
    private final CityResolver cityResolver;
    private final MemberRepository memberRepository;
    private final Mailer mailer;
    private final MailTemplates mailTemplates;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public OrganisationDto getOrganisation(Long cityId) {
        return organisationMapper.toOrganisationDto(getValidOrganisation(cityResolver.getAdminCity(cityId)));
    }

    @Transactional
    public OrganisationDto updateOrganisation(Long cityId, OrganisationUpdateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Organisation organisation = getValidOrganisation(city);
        validateVersion(organisation, request.getVersion());
        Member admin = getValidMemberBy(adminId);
        String oldIban = organisation.getIban();
        String oldName = organisation.getName();
        applyChanges(organisation, request, admin);
        // Version conflicts and constraint errors surface here, before anyone is told about the change
        organisationRepository.flush();
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.ORGANISATION_UPDATED)
                .target(AuditTargetTypeEnum.ORGANISATION, organisation.getId().longValue(), organisation.getName())
                .city(city)
                .details(new AuditDetails()
                        .change("nimi", oldName, organisation.getName())
                        .change("IBAN", oldIban, organisation.getIban())));
        log.info("Organisation details updated: cityId={}, adminId={}, ibanChanged={}", city.getId(), adminId,
                ibanChanged(oldIban, organisation));
        if (ibanChanged(oldIban, organisation)) {
            notifyAdminsOfIbanChange(oldIban, organisation, city, admin);
        }
        return organisationMapper.toOrganisationDto(organisation);
    }

    // Every city has its row from the start (CityService makes it with the city)
    private Organisation getValidOrganisation(City city) {
        return organisationRepository.findByCity(city.getId())
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // JPA checks the version it loaded itself; this compares the version the admin's form was loaded with
    private static void validateVersion(Organisation organisation, Long requestVersion) {
        if (!organisation.getVersion().equals(requestVersion)) {
            throw new ObjectOptimisticLockingFailureException(Organisation.class, organisation.getId());
        }
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private void applyChanges(Organisation organisation, OrganisationUpdateRequestDto request, Member admin) {
        organisation.setName(request.getName().strip());
        organisation.setIban(Iban.normalize(request.getIban()));
        organisation.setUpdatedBy(admin);
        organisation.setUpdatedAt(OffsetDateTime.now(clock));
    }

    private static boolean ibanChanged(String oldIban, Organisation organisation) {
        return !Objects.equals(oldIban, organisation.getIban());
    }

    // The change stays saved even when an email fails: the admin who made it should not be blocked by a mail server
    private void notifyAdminsOfIbanChange(String oldIban, Organisation organisation, City city, Member changedBy) {
        for (Member admin : memberRepository.findActiveAdmins()) {
            try {
                mailer.send(createIbanChangedEmail(admin, oldIban, organisation, city, changedBy));
            } catch (MailSendFailedException e) {
                log.error("IBAN change email not sent: adminId={}, reason={}", admin.getId(), e.getMessage());
            }
        }
        log.info("IBAN change emailed to admins: changedBy={}", changedBy.getId());
    }

    private MailMessage createIbanChangedEmail(Member admin, String oldIban, Organisation organisation, City city,
                                               Member changedBy) {
        String changedAt = organisation.getUpdatedAt().atZoneSameInstant(ClockConfig.APP_ZONE).format(EMAIL_TIME);
        return mailTemplates.render(admin.getEmail(), "RevKassa: ühingu IBAN muudeti", "iban-changed", Map.of(
                "name", admin.getDisplayName(),
                "changedBy", changedBy.getDisplayName(),
                "changedAt", changedAt,
                "cityName", city.getName(),
                "oldIban", oldIban == null ? NO_IBAN : Iban.group(oldIban),
                "newIban", Iban.group(organisation.getIban()),
                "payeeName", organisation.getName()));
    }
}
