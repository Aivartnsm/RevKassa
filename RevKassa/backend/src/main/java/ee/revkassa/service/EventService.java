package ee.revkassa.service;

import ee.revkassa.controller.admin.dashboard.dto.UpcomingEventDto;
import ee.revkassa.controller.admin.event.dto.EventCreateRequestDto;
import ee.revkassa.controller.admin.event.dto.EventDto;
import ee.revkassa.controller.admin.event.dto.EventFeeDto;
import ee.revkassa.controller.admin.event.dto.EventFeePeriodDto;
import ee.revkassa.controller.admin.event.dto.EventFeePeriodRequestDto;
import ee.revkassa.controller.admin.event.dto.EventFeeRequestDto;
import ee.revkassa.controller.admin.event.dto.EventFeesUpdateRequestDto;
import ee.revkassa.controller.admin.event.dto.EventSummaryDto;
import ee.revkassa.controller.admin.event.dto.EventUpdateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.event.Event;
import ee.revkassa.persistence.event.EventMapper;
import ee.revkassa.persistence.event.EventRepository;
import ee.revkassa.persistence.event.EventStatusEnum;
import ee.revkassa.persistence.eventbudgetline.BudgetTotal;
import ee.revkassa.persistence.eventbudgetline.EventBudgetLineRepository;
import ee.revkassa.persistence.eventlevelfee.EventLevelFee;
import ee.revkassa.persistence.eventlevelfee.EventLevelFeeRepository;
import ee.revkassa.persistence.eventparticipant.EventParticipant;
import ee.revkassa.persistence.eventparticipant.EventParticipantMapper;
import ee.revkassa.persistence.eventparticipant.EventParticipantRepository;
import ee.revkassa.persistence.eventparticipant.ParticipantTotal;
import ee.revkassa.persistence.eventmandatorylevel.EventMandatoryLevel;
import ee.revkassa.persistence.eventmandatorylevel.EventMandatoryLevelRepository;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.membershiplevel.MembershipLevelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Club events and their fee table (B28). The admin list is one city's; an event stays in the city it was created in,
 * and changes to it go by its own id, never by the request's city (B52e). A new event is a DRAFT that members do not see; publishing shows it to them
 * and only then can sign-up be opened. Only DRAFT and PUBLISHED events can be changed. Nothing is deleted: a mistaken
 * event is cancelled. The fee table has price periods (from a date on) with a fee per level; saving it raises the
 * event's version, so it conflicts with a parallel edit of the event like any other change. Participants and their
 * fees: EventParticipantService; the budget: EventBudgetService.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EventService {

    private static final Comparator<LocalDate> FROM_THE_START_FIRST = Comparator.nullsFirst(Comparator.naturalOrder());

    private final EventRepository eventRepository;
    private final EventMapper eventMapper;
    private final EventLevelFeeRepository eventLevelFeeRepository;
    private final EventParticipantRepository eventParticipantRepository;
    private final EventParticipantMapper eventParticipantMapper;
    private final EventBudgetLineRepository eventBudgetLineRepository;
    private final EventBudgetService eventBudgetService;
    private final MembershipLevelRepository membershipLevelRepository;
    private final EventMandatoryLevelRepository eventMandatoryLevelRepository;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<EventSummaryDto> getEvents(Long cityId) {
        List<Event> events = eventRepository.findCityEvents(cityResolver.getAdminCity(cityId).getId());
        List<Long> eventIds = events.stream().map(Event::getId).toList();
        Map<Long, ParticipantTotal> totals = participantTotalsOf(eventIds);
        Map<Long, BudgetTotal> budgets = budgetTotalsOf(eventIds);
        return events.stream()
                .map(event -> toEventSummaryDto(event, totals, budgets))
                .toList();
    }

    /**
     * The detail view, with the participants and fees not charged yet. Also the answer to every participant change.
     */
    @Transactional(readOnly = true)
    public EventDto getEvent(Long eventId) {
        return toEventDto(getValidEventBy(eventId));
    }

    /**
     * A new event is a DRAFT with sign-up closed and no fees: the admin sets the fees, publishes, then opens sign-up.
     */
    @Transactional
    public EventDto createEvent(Long cityId, EventCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Event event = eventMapper.toEvent(request);
        normalizeTexts(event);
        event.setCity(city);
        event.setStatus(EventStatusEnum.DRAFT);
        event.setSignupOpen(false);
        event.setCreatedBy(memberRepository.getReferenceById(adminId));
        OffsetDateTime now = now();
        event.setCreatedAt(now);
        event.setUpdatedAt(now);
        eventRepository.save(event);
        saveMandatoryLevels(event, request.getMandatoryLevelIds());
        recordInAuditLog(AuditActionEnum.EVENT_CREATED, event, adminId, new AuditDetails()
                .add("algus", AuditDetails.time(event.getStartsAt()))
                .add("koht", event.getLocation()));
        log.info("Event created: eventId={}, cityId={}, adminId={}", event.getId(), city.getId(), adminId);
        return toEventDto(event);
    }

    @Transactional
    public EventDto updateEvent(Long eventId, EventUpdateRequestDto request, Long adminId) {
        Event event = getValidEditableEventBy(eventId, request.getVersion());
        validateSignupAllowed(event, request.getSignupOpen());
        AuditDetails changes = describeChanges(event, request);
        eventMapper.updateEvent(request, event);
        normalizeTexts(event);
        event.setUpdatedAt(now());
        eventRepository.flush();
        if (request.getMandatoryLevelIds() != null) {
            eventMandatoryLevelRepository.deleteEventLevels(eventId);
            saveMandatoryLevels(event, request.getMandatoryLevelIds());
        }
        recordInAuditLog(AuditActionEnum.EVENT_UPDATED, event, adminId, changes);
        log.info("Event updated: eventId={}, signupOpen={}, adminId={}", eventId, event.getSignupOpen(), adminId);
        return toEventDto(event);
    }

    @Transactional
    public EventDto publishEvent(Long eventId, Long adminId) {
        Event event = getValidEventForUpdateBy(eventId);
        validateEditable(event);
        if (event.getStatus() != EventStatusEnum.DRAFT) {
            throw new ForbiddenException(Error.EVENT_ALREADY_PUBLISHED);
        }
        changeStatus(event, EventStatusEnum.PUBLISHED);
        recordInAuditLog(AuditActionEnum.EVENT_PUBLISHED, event, adminId, new AuditDetails());
        log.info("Event published: eventId={}, adminId={}", eventId, adminId);
        return toEventDto(event);
    }

    /**
     * Only while nobody takes part: members who joined must not lose sight of the event. Sign-up closes.
     */
    @Transactional
    public EventDto unpublishEvent(Long eventId, Long adminId) {
        Event event = getValidEventForUpdateBy(eventId);
        validatePublished(event);
        if (participantTotalsOf(List.of(eventId)).containsKey(eventId)) {
            throw new ForbiddenException(Error.EVENT_HAS_PARTICIPANTS);
        }
        event.setSignupOpen(false);
        changeStatus(event, EventStatusEnum.DRAFT);
        recordInAuditLog(AuditActionEnum.EVENT_UNPUBLISHED, event, adminId, new AuditDetails());
        log.info("Event unpublished: eventId={}, adminId={}", eventId, adminId);
        return toEventDto(event);
    }

    /**
     * Replaces the whole fee table. Rows of 0 are stored too, so a period with only free levels stays a period.
     */
    @Transactional
    public EventDto updateFees(Long eventId, EventFeesUpdateRequestDto request, Long adminId) {
        Event event = getValidEditableEventBy(eventId, request.getVersion());
        Map<Long, MembershipLevel> levels = getValidLevelsBy(request.getPeriods());
        // The event row first: a parallel save waits for it and then fails on the version, before touching the fees
        event.setUpdatedAt(now());
        eventRepository.flush();
        eventLevelFeeRepository.deleteEventFees(eventId);
        eventLevelFeeRepository.saveAll(createFees(event, request.getPeriods(), levels));
        recordInAuditLog(AuditActionEnum.EVENT_FEES_UPDATED, event, adminId,
                new AuditDetails().add("hinnaperioode", request.getPeriods().size()));
        log.info("Event fees saved: eventId={}, periods={}, adminId={}", eventId, request.getPeriods().size(), adminId);
        return toEventDto(event);
    }

    private void recordInAuditLog(AuditActionEnum action, Event event, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.EVENT, event.getId(), event.getName())
                .details(details)
                .city(event.getCity()));
    }

    // Read before the change is applied; a long description is only mentioned, not copied
    private static AuditDetails describeChanges(Event event, EventUpdateRequestDto request) {
        AuditDetails details = new AuditDetails()
                .change("nimi", event.getName(), request.getName().strip())
                .change("algus", AuditDetails.time(event.getStartsAt()), AuditDetails.time(request.getStartsAt()))
                .change("koht", event.getLocation(), blankToNull(request.getLocation()))
                .change("registreerimine avatud", event.getSignupOpen(), request.getSignupOpen());
        if (!Objects.equals(event.getDescription(), blankToNull(request.getDescription()))) {
            details.addText("kirjeldus muudetud");
        }
        return details;
    }

    /**
     * The city's draft and published events from now on, soonest first: the admin overview card.
     */
    @Transactional(readOnly = true)
    public List<UpcomingEventDto> getUpcomingEvents(City city, int limit) {
        List<Event> events = eventRepository.findUpcoming(city.getId(), now(), PageRequest.of(0, limit));
        Map<Long, ParticipantTotal> totals = participantTotalsOf(events.stream().map(Event::getId).toList());
        return events.stream()
                .map(event -> toUpcomingEventDto(event, totals))
                .toList();
    }

    // ---- reading ----

    private Event getValidEventBy(Long eventId) {
        return eventRepository.findWithCreator(eventId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // Events without active participants have no row in the query result
    private Map<Long, ParticipantTotal> participantTotalsOf(Collection<Long> eventIds) {
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        return eventParticipantRepository.findActiveTotals(eventIds).stream()
                .collect(Collectors.toMap(ParticipantTotal::eventId, Function.identity()));
    }

    // Events without budget lines have no row in the query result
    private Map<Long, BudgetTotal> budgetTotalsOf(Collection<Long> eventIds) {
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        return eventBudgetLineRepository.findTotals(eventIds).stream()
                .collect(Collectors.toMap(BudgetTotal::eventId, Function.identity()));
    }

    private EventSummaryDto toEventSummaryDto(Event event, Map<Long, ParticipantTotal> totals,
                                              Map<Long, BudgetTotal> budgets) {
        ParticipantTotal total = totals.getOrDefault(event.getId(), ParticipantTotal.none(event.getId()));
        BudgetTotal budget = budgets.getOrDefault(event.getId(), BudgetTotal.none(event.getId()));
        EventSummaryDto dto = eventMapper.toEventSummaryDto(event);
        dto.setParticipantCount(total.participantCount());
        dto.setFeeIncomeCents(total.feeCents());
        dto.setPlannedResultCents(total.feeCents() - budget.plannedCents());
        dto.setActualResultCents(total.feeCents() - budget.actualCents());
        return dto;
    }

    private EventDto toEventDto(Event event) {
        List<EventParticipant> participants = eventParticipantRepository.findEventParticipants(event.getId());
        List<EventParticipant> active = participants.stream().filter(EventParticipant::isActive).toList();
        List<EventParticipant> uncharged = active.stream().filter(participant -> !participant.isCharged()).toList();
        EventDto dto = eventMapper.toEventDto(event);
        dto.setParticipantCount(active.size());
        dto.setFeeIncomeCents(feeSumOf(active));
        dto.setUnchargedCount(uncharged.size());
        dto.setUnchargedCents(feeSumOf(uncharged));
        dto.setFeePeriods(feePeriodsOf(event));
        dto.setParticipants(eventParticipantMapper.toEventParticipantDtos(participants));
        dto.setBudget(eventBudgetService.budgetOf(event.getId(), dto.getFeeIncomeCents()));
        List<Long> mandatoryLevelIds = eventMandatoryLevelRepository.findLevelIds(event.getId());
        dto.setMandatoryLevelIds(mandatoryLevelIds);
        dto.setMissingMandatoryCount(event.isEditable() ? findMissingMandatory(event.getId(), mandatoryLevelIds).size() : 0);
        return dto;
    }

    private static long feeSumOf(List<EventParticipant> participants) {
        return participants.stream().mapToLong(EventParticipant::getFeeCents).sum();
    }

    /**
     * Every period, the one from the start always included, each with the same levels: every active level and the
     * deactivated levels that have a fee above 0 somewhere, as their members can still take part.
     */
    private List<EventFeePeriodDto> feePeriodsOf(Event event) {
        List<EventLevelFee> rows = eventLevelFeeRepository.findEventFees(event.getId());
        Map<FeeKey, Long> amounts = rows.stream()
                .collect(Collectors.toMap(row -> new FeeKey(row.getValidFrom(), row.getLevel().getId()),
                        EventLevelFee::getAmountCents));
        Set<Long> levelsWithFee = rows.stream()
                .filter(row -> row.getAmountCents() > 0)
                .map(row -> row.getLevel().getId())
                .collect(Collectors.toSet());
        List<MembershipLevel> levels = membershipLevelRepository.findAllLevels().stream()
                .filter(level -> level.getActive() || levelsWithFee.contains(level.getId()))
                .toList();
        return periodStartsOf(rows).stream()
                .map(validFrom -> new EventFeePeriodDto(validFrom, feesOf(validFrom, levels, amounts)))
                .toList();
    }

    private static List<LocalDate> periodStartsOf(List<EventLevelFee> rows) {
        Set<LocalDate> starts = new TreeSet<>(FROM_THE_START_FIRST);
        starts.add(null);
        rows.forEach(row -> starts.add(row.getValidFrom()));
        return new ArrayList<>(starts);
    }

    private static List<EventFeeDto> feesOf(LocalDate validFrom, List<MembershipLevel> levels, Map<FeeKey, Long> amounts) {
        return levels.stream()
                .map(level -> new EventFeeDto(level.getId(), level.getName(), level.getActive(),
                        amounts.getOrDefault(new FeeKey(validFrom, level.getId()), 0L)))
                .toList();
    }

    private UpcomingEventDto toUpcomingEventDto(Event event, Map<Long, ParticipantTotal> totals) {
        UpcomingEventDto dto = eventMapper.toUpcomingEventDto(event);
        dto.setParticipantCount(totals.getOrDefault(event.getId(), ParticipantTotal.none(event.getId())).participantCount());
        return dto;
    }

    // ---- changing (also used by EventParticipantService) ----

    private Event getValidEditableEventBy(Long eventId, Long requestVersion) {
        Event event = getValidEventBy(eventId);
        validateEditable(event);
        validateVersion(event, requestVersion);
        return event;
    }

    Event getValidEventForUpdateBy(Long eventId) {
        return eventRepository.findForUpdate(eventId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    static void validateEditable(Event event) {
        if (!event.isEditable()) {
            throw new ForbiddenException(Error.EVENT_NOT_EDITABLE);
        }
    }

    static void validatePublished(Event event) {
        validateEditable(event);
        if (event.getStatus() != EventStatusEnum.PUBLISHED) {
            throw new ForbiddenException(Error.EVENT_NOT_PUBLISHED);
        }
    }

    // JPA checks the version it loaded itself; this compares the version the admin's form was loaded with
    private static void validateVersion(Event event, Long requestVersion) {
        if (!event.getVersion().equals(requestVersion)) {
            throw new ObjectOptimisticLockingFailureException(Event.class, event.getId());
        }
    }

    // Members can only sign up to an event they can see
    private static void validateSignupAllowed(Event event, boolean signupOpen) {
        if (signupOpen && event.getStatus() != EventStatusEnum.PUBLISHED) {
            throw new ForbiddenException(Error.EVENT_NOT_PUBLISHED);
        }
    }

    // Active members of the mandatory levels in the event's city with no row on the event; nobody when no level is mandatory
    List<Member> findMissingMandatory(Long eventId, List<Long> mandatoryLevelIds) {
        return mandatoryLevelIds.isEmpty() ? List.of() : memberRepository.findMissingMandatory(eventId, mandatoryLevelIds);
    }

    List<Long> findMandatoryLevelIds(Long eventId) {
        return eventMandatoryLevelRepository.findLevelIds(eventId);
    }

    private void saveMandatoryLevels(Event event, List<Long> levelIds) {
        if (levelIds == null || levelIds.isEmpty()) {
            return;
        }
        List<Long> distinctIds = levelIds.stream().distinct().toList();
        List<MembershipLevel> levels = membershipLevelRepository.findAllById(distinctIds);
        if (levels.size() != distinctIds.size()) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
        eventMandatoryLevelRepository.saveAll(levels.stream().map(level -> {
            EventMandatoryLevel mandatory = new EventMandatoryLevel();
            mandatory.setEvent(event);
            mandatory.setLevel(level);
            return mandatory;
        }).toList());
    }

    void changeStatus(Event event, EventStatusEnum status) {
        event.setStatus(status);
        event.setUpdatedAt(now());
        eventRepository.flush();
    }

    private Map<Long, MembershipLevel> getValidLevelsBy(List<EventFeePeriodRequestDto> periods) {
        List<Long> levelIds = periods.stream()
                .flatMap(period -> period.getFees().stream())
                .map(EventFeeRequestDto::getLevelId)
                .distinct()
                .toList();
        Map<Long, MembershipLevel> levels = membershipLevelRepository.findAllById(levelIds).stream()
                .collect(Collectors.toMap(MembershipLevel::getId, Function.identity()));
        if (levels.size() != levelIds.size()) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
        return levels;
    }

    private static List<EventLevelFee> createFees(Event event, List<EventFeePeriodRequestDto> periods,
                                                  Map<Long, MembershipLevel> levels) {
        return periods.stream()
                .flatMap(period -> period.getFees().stream()
                        .map(fee -> createFee(event, period.getValidFrom(), levels.get(fee.getLevelId()), fee.getAmountCents())))
                .toList();
    }

    private static EventLevelFee createFee(Event event, LocalDate validFrom, MembershipLevel level, long amountCents) {
        EventLevelFee fee = new EventLevelFee();
        fee.setEvent(event);
        fee.setLevel(level);
        fee.setValidFrom(validFrom);
        fee.setAmountCents(amountCents);
        return fee;
    }

    private static void normalizeTexts(Event event) {
        event.setName(event.getName().strip());
        event.setLocation(blankToNull(event.getLocation()));
        event.setDescription(blankToNull(event.getDescription()));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    // validFrom null = the period from the start
    private record FeeKey(LocalDate validFrom, Long levelId) {
    }
}
