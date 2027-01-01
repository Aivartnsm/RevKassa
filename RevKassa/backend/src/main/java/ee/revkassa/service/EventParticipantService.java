package ee.revkassa.service;

import ee.revkassa.controller.admin.event.dto.EventDto;
import ee.revkassa.controller.admin.event.dto.ParticipantFeeUpdateRequestDto;
import ee.revkassa.controller.admin.event.dto.ParticipantsAddRequestDto;
import ee.revkassa.controller.admin.event.dto.ParticipantsAddResponseDto;
import ee.revkassa.controller.admin.event.dto.SkippedMemberDto;
import ee.revkassa.controller.admin.event.dto.SkippedMemberDto.SkipReasonEnum;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.event.Event;
import ee.revkassa.persistence.event.EventStatusEnum;
import ee.revkassa.persistence.eventlevelfee.EventLevelFeeRepository;
import ee.revkassa.persistence.eventparticipant.EventParticipant;
import ee.revkassa.persistence.eventparticipant.EventParticipantRepository;
import ee.revkassa.persistence.eventparticipant.EventParticipantStatusEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Event participants and their fees (B29). Joining copies the member's level and the fee of the price period holding
 * the join day (Tallinn date); the balance does not change until an admin charges the fees. Charging, a fee change
 * after charging, removing and cancelling add, change and delete the participant's claim through ClaimService, so it is
 * the fee while they are active and charged, unless the treasurer changed the claim: a lower fee then never gives back
 * more than is left of it, and a claim the treasurer deleted or moved to another member or city is left alone.
 * Every change locks the event row first, so changes to one event (and its status) run one after another. Price
 * periods: EventFeeTable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EventParticipantService {

    private static final String CLUB_SUFFIX = " (30 klubi)";
    private static final DateTimeFormatter SOURCE_FORMAT = DateTimeFormatter.ofPattern("'Lisatud 'dd.MM");

    private final EventService eventService;
    private final EventParticipantRepository eventParticipantRepository;
    private final EventLevelFeeRepository eventLevelFeeRepository;
    private final MemberRepository memberRepository;
    private final ClaimRepository claimRepository;
    private final ClaimService claimService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    /**
     * Inactive members and members already taking part are skipped; a removed member joins again. An unknown member
     * adds nobody.
     */
    @Transactional
    public ParticipantsAddResponseDto addParticipants(Long eventId, ParticipantsAddRequestDto request, Long adminId) {
        Event event = eventService.getValidEventForUpdateBy(eventId);
        EventService.validateEditable(event);
        List<Long> memberIds = request.getMemberIds().stream().distinct().toList();
        Map<Long, Member> members = getValidMembersBy(memberIds);
        Map<Long, EventParticipant> existing = eventParticipantRepository.findByMembers(eventId, memberIds).stream()
                .collect(Collectors.toMap(participant -> participant.getMember().getId(), Function.identity()));
        OffsetDateTime now = now();
        EventFeeTable fees = EventFeeTable.of(eventLevelFeeRepository.findEventFees(eventId));
        Member admin = memberRepository.getReferenceById(adminId);
        List<SkippedMemberDto> skipped = new ArrayList<>();
        List<String> addedNames = new ArrayList<>();
        for (Long memberId : memberIds) {
            Member member = members.get(memberId);
            EventParticipant participant = existing.get(memberId);
            SkipReasonEnum reason = skipReasonOf(member, participant);
            if (reason != null) {
                skipped.add(new SkippedMemberDto(memberId, reason));
                continue;
            }
            join(event, member, participant, fees.feeFor(member, EventFeeTable.dayOf(now)), admin, now);
            addedNames.add(member.getDisplayName());
        }
        recordInAuditLog(AuditActionEnum.EVENT_PARTICIPANTS_ADDED, event, adminId, new AuditDetails()
                .add("lisatud", addedNames.isEmpty() ? null : String.join(", ", addedNames))
                .add("vahele jäetud", skipped.isEmpty() ? null : skipped.size()));
        log.info("Event participants added: eventId={}, added={}, skipped={}, adminId={}",
                eventId, memberIds.size() - skipped.size(), skipped.size(), adminId);
        return new ParticipantsAddResponseDto(eventService.getEvent(eventId), skipped);
    }

    /**
     * Publishing adds the active members of the mandatory levels as participants, with their level's fee of today. Only
     * members whose home city is the event's: another city's event never adds or charges anyone by itself.
     */
    @Transactional
    public EventDto publishEvent(Long eventId, Long adminId) {
        eventService.publishEvent(eventId, adminId);
        Event event = eventService.getValidEventForUpdateBy(eventId);
        int added = addMissingMandatory(event, adminId);
        if (added > 0) {
            recordInAuditLog(AuditActionEnum.EVENT_PARTICIPANTS_ADDED, event, adminId,
                    new AuditDetails().add("kohustuslikke lisatud", added));
        }
        log.info("Mandatory participants added on publishing: eventId={}, added={}, adminId={}", eventId, added, adminId);
        return eventService.getEvent(eventId);
    }

    /**
     * "Lisa puuduvad kohustuslikud": members who joined a mandatory level later, or levels made mandatory after
     * publishing. A member the admin removed (excused) is not added again.
     */
    @Transactional
    public EventDto addMandatoryParticipants(Long eventId, Long adminId) {
        Event event = eventService.getValidEventForUpdateBy(eventId);
        EventService.validatePublished(event);
        int added = addMissingMandatory(event, adminId);
        recordInAuditLog(AuditActionEnum.EVENT_PARTICIPANTS_ADDED, event, adminId,
                new AuditDetails().add("kohustuslikke lisatud", added));
        log.info("Mandatory participants added: eventId={}, added={}, adminId={}", eventId, added, adminId);
        return eventService.getEvent(eventId);
    }

    /**
     * "Võta tasud": every active participant not charged yet gets a claim, also with a fee of 0.
     */
    @Transactional
    public EventDto chargeFees(Long eventId, Long adminId) {
        Event event = eventService.getValidEventForUpdateBy(eventId);
        EventService.validatePublished(event);
        int charged = chargeRemainingFees(event, adminId);
        recordInAuditLog(AuditActionEnum.EVENT_FEES_CHARGED, event, adminId,
                new AuditDetails().add("osalejaid", charged));
        log.info("Event fees charged: eventId={}, participants={}, adminId={}", eventId, charged, adminId);
        return eventService.getEvent(eventId);
    }

    /**
     * Before charging only the fee changes; after it also the claim, and the member sees the note.
     */
    @Transactional
    public EventDto changeFee(Long eventId, Long memberId, ParticipantFeeUpdateRequestDto request, Long adminId) {
        Event event = eventService.getValidEventForUpdateBy(eventId);
        EventService.validateEditable(event);
        EventParticipant participant = getValidActiveParticipantBy(eventId, memberId);
        long difference = request.getFeeCents() - participant.getFeeCents();
        if (participant.isCharged() && difference != 0) {
            changeClaim(participant, difference, cleanNote(request.getNote()), adminId);
        }
        recordInAuditLog(AuditActionEnum.EVENT_PARTICIPANT_FEE_CHANGED, event, adminId, new AuditDetails()
                .add("liige", participant.getMember().getDisplayName())
                .changeEuro("tasu", participant.getFeeCents(), request.getFeeCents())
                .add("märkus", request.getNote()));
        participant.setFeeCents(request.getFeeCents());
        log.info("Event participant fee changed: eventId={}, memberId={}, charged={}, adminId={}",
                eventId, memberId, participant.isCharged(), adminId);
        return eventService.getEvent(eventId);
    }

    /**
     * The row stays, as REMOVED; a charged fee's claim is deleted.
     */
    @Transactional
    public EventDto removeParticipant(Long eventId, Long memberId, Long adminId) {
        Event event = eventService.getValidEventForUpdateBy(eventId);
        EventService.validateEditable(event);
        EventParticipant participant = getValidActiveParticipantBy(eventId, memberId);
        remove(participant, adminId, now());
        recordInAuditLog(AuditActionEnum.EVENT_PARTICIPANT_REMOVED, event, adminId, new AuditDetails()
                .add("liige", participant.getMember().getDisplayName()));
        log.info("Event participant removed: eventId={}, memberId={}, adminId={}", eventId, memberId, adminId);
        return eventService.getEvent(eventId);
    }

    /**
     * After the event: the remaining fees are charged and nothing can be changed any more. Sign-up closes.
     */
    @Transactional
    public EventDto closeEvent(Long eventId, Long adminId) {
        Event event = eventService.getValidEventForUpdateBy(eventId);
        EventService.validatePublished(event);
        int charged = chargeRemainingFees(event, adminId);
        event.setSignupOpen(false);
        eventService.changeStatus(event, EventStatusEnum.CLOSED);
        recordInAuditLog(AuditActionEnum.EVENT_CLOSED, event, adminId,
                new AuditDetails().add("tasud võetud osalejatelt", charged));
        log.info("Event closed: eventId={}, charged={}, adminId={}", eventId, charged, adminId);
        return eventService.getEvent(eventId);
    }

    /**
     * Every active participant is removed, with the claims of charged fees. Sign-up closes.
     */
    @Transactional
    public EventDto cancelEvent(Long eventId, Long adminId) {
        Event event = eventService.getValidEventForUpdateBy(eventId);
        EventService.validateEditable(event);
        List<EventParticipant> active = eventParticipantRepository.findActive(eventId);
        OffsetDateTime now = now();
        active.forEach(participant -> remove(participant, adminId, now));
        event.setSignupOpen(false);
        eventService.changeStatus(event, EventStatusEnum.CANCELLED);
        recordInAuditLog(AuditActionEnum.EVENT_CANCELLED, event, adminId,
                new AuditDetails().add("eemaldatud osalejaid", active.size()));
        log.info("Event cancelled: eventId={}, removed={}, adminId={}", eventId, active.size(), adminId);
        return eventService.getEvent(eventId);
    }

    private void recordInAuditLog(AuditActionEnum action, Event event, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.EVENT, event.getId(), event.getName())
                .details(details)
                .city(event.getCity()));
    }

    // ---- adding ----

    private int addMissingMandatory(Event event, Long adminId) {
        List<Member> missing = eventService.findMissingMandatory(event.getId(), eventService.findMandatoryLevelIds(event.getId()));
        if (missing.isEmpty()) {
            return 0;
        }
        OffsetDateTime now = now();
        EventFeeTable fees = EventFeeTable.of(eventLevelFeeRepository.findEventFees(event.getId()));
        Member admin = memberRepository.getReferenceById(adminId);
        missing.forEach(member -> join(event, member, null, fees.feeFor(member, EventFeeTable.dayOf(now)), admin, now));
        return missing.size();
    }

    private Map<Long, Member> getValidMembersBy(List<Long> memberIds) {
        Map<Long, Member> members = memberRepository.findWithLevels(memberIds).stream()
                .collect(Collectors.toMap(Member::getId, Function.identity()));
        if (members.size() != memberIds.size()) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
        return members;
    }

    private static SkipReasonEnum skipReasonOf(Member member, EventParticipant participant) {
        if (!member.getActive()) {
            return SkipReasonEnum.MEMBER_NOT_ACTIVE;
        }
        if (participant != null && participant.isActive()) {
            return SkipReasonEnum.ALREADY_PARTICIPANT;
        }
        return null;
    }

    /**
     * Also used when a member signs up themselves (MemberEventService): then addedBy is the member. A removed member's
     * row becomes active again, as if they joined now. The balance does not change.
     */
    void join(Event event, Member member, EventParticipant removed, long feeCents, Member addedBy, OffsetDateTime now) {
        EventParticipant participant = removed == null ? new EventParticipant() : removed;
        participant.setEvent(event);
        participant.setMember(member);
        participant.setLevel(member.getLevel());
        participant.setFeeCents(feeCents);
        participant.setStatus(EventParticipantStatusEnum.ACTIVE);
        participant.setAddedBy(addedBy);
        participant.setAddedAt(now);
        participant.setRemovedAt(null);
        participant.setChargedAt(null);
        participant.setClaim(null);
        eventParticipantRepository.save(participant);
    }

    // ---- charging ----

    // Claims added together share a batch id, like everywhere
    private int chargeRemainingFees(Event event, Long adminId) {
        List<EventParticipant> uncharged = eventParticipantRepository.findUncharged(event.getId());
        UUID batchId = uncharged.size() > 1 ? UUID.randomUUID() : null;
        OffsetDateTime now = now();
        for (EventParticipant participant : uncharged) {
            addClaim(participant, participant.getFeeCents(), batchId, adminId, now);
            participant.setChargedAt(now);
        }
        return uncharged.size();
    }

    private void addClaim(EventParticipant participant, long amountCents, UUID batchId, Long adminId, OffsetDateTime now) {
        Event event = participant.getEvent();
        LocalDate today = EventFeeTable.dayOf(now);
        boolean freeForClub = amountCents == 0 && participant.getMember().getFlatFeeClub();
        ClaimData data = new ClaimData(participant.getMember().getId(), event.getCity().getId(), amountCents,
                freeForClub ? event.getName() + CLUB_SUFFIX : event.getName(), today, null, SOURCE_FORMAT.format(today), null, null);
        participant.setClaim(claimRepository.getReferenceById(claimService.addClaim(data, ClaimTypeEnum.EVENT, batchId, adminId)));
    }

    // ---- changing one participant ----

    private EventParticipant getValidActiveParticipantBy(Long eventId, Long memberId) {
        EventParticipant participant = eventParticipantRepository.findByMember(eventId, memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        if (!participant.isActive()) {
            throw new ForbiddenException(Error.PARTICIPANT_NOT_ACTIVE);
        }
        return participant;
    }

    // Lowering never gives back more than is left of the claim; a rise makes a new claim when there is none to change
    private void changeClaim(EventParticipant participant, long difference, String note, Long adminId) {
        Claim claim = findClaimOf(participant).orElse(null);
        if (claim != null) {
            long lowest = Math.min(claim.getAmountCents(), 0);
            claimService.changeAmount(claim, Math.max(claim.getAmountCents() + difference, lowest), note, adminId);
        } else if (difference > 0) {
            addClaim(participant, difference, null, adminId, now());
        }
    }

    // Empty when the treasurer deleted it or moved it to another member or city
    private static Optional<Claim> findClaimOf(EventParticipant participant) {
        return Optional.ofNullable(participant.getClaim())
                .filter(claim -> !claim.isDeleted())
                .filter(claim -> claim.getMember().getId().equals(participant.getMember().getId()))
                .filter(claim -> claim.getCity().getId().equals(participant.getEvent().getCity().getId()));
    }

    private static String cleanNote(String note) {
        return note == null || note.isBlank() ? null : note.strip();
    }

    private void remove(EventParticipant participant, Long adminId, OffsetDateTime now) {
        findClaimOf(participant).ifPresent(claim -> claimService.deleteClaim(claim.getId(), claim.getVersion(), adminId));
        participant.setStatus(EventParticipantStatusEnum.REMOVED);
        participant.setRemovedAt(now);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
