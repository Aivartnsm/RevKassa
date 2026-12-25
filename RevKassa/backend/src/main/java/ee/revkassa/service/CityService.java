package ee.revkassa.service;

import ee.revkassa.controller.admin.city.dto.CityCreateRequestDto;
import ee.revkassa.controller.admin.city.dto.CityDto;
import ee.revkassa.controller.admin.city.dto.CityUpdateRequestDto;
import ee.revkassa.controller.city.dto.CityOptionDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.city.CityMapper;
import ee.revkassa.persistence.city.CityMemberCount;
import ee.revkassa.persistence.city.CityRepository;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The cities where the organisation has a bar. A city is never deleted (members and, later, stock, cash and events
 * refer to it), only deactivated: hidden from new choices while what refers to it keeps it.
 * A new city starts without a payee and fees, and with only admins keeping watch (valve), until an admin sets them.
 * At least one city always stays active, because a new member without a chosen city gets the first active one.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CityService {

    private final CityRepository cityRepository;
    private final CityMapper cityMapper;
    private final OrganisationRepository organisationRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<CityDto> getCities() {
        Map<Long, Long> memberCounts = cityRepository.countActiveMembersByCity().stream()
                .collect(Collectors.toMap(CityMemberCount::cityId, CityMemberCount::memberCount));
        return cityRepository.findAllCities().stream()
                .map(city -> toCityDto(city, memberCounts.getOrDefault(city.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CityOptionDto> getActiveCities() {
        return cityMapper.toCityOptionDtos(cityRepository.findAllActiveByName());
    }

    @Transactional
    public CityDto createCity(CityCreateRequestDto request, Long adminId) {
        String name = request.getName().strip();
        validateNameFree(name, null);
        City city = cityRepository.save(createCity(name));
        organisationRepository.save(createOrganisation(city));
        recordInAuditLog(AuditActionEnum.CITY_CREATED, city, adminId, new AuditDetails());
        log.info("City created: cityId={}, adminId={}", city.getId(), adminId);
        return toCityDto(city, 0L);
    }

    @Transactional
    public CityDto updateCity(Long cityId, CityUpdateRequestDto request, Long adminId) {
        City city = getValidCityBy(cityId);
        String name = request.getName().strip();
        validateNameFree(name, cityId);
        if (city.getActive() && !request.getActive()) {
            validateAnotherActiveCityExists(city);
        }
        AuditDetails changes = new AuditDetails()
                .change("nimi", city.getName(), name)
                .change("aktiivne", city.getActive(), request.getActive());
        city.setName(name);
        city.setActive(request.getActive());
        recordInAuditLog(AuditActionEnum.CITY_UPDATED, city, adminId, changes);
        cityRepository.flush();
        log.info("City updated: cityId={}, active={}, adminId={}", cityId, city.getActive(), adminId);
        return toCityDto(city, cityRepository.countActiveMembers(cityId));
    }

    // ---- helpers ----

    private CityDto toCityDto(City city, long memberCount) {
        CityDto dto = cityMapper.toCityDto(city);
        dto.setMemberCount(memberCount);
        return dto;
    }

    // Case does not matter, like the unique index on lower(name)
    private void validateNameFree(String name, Long ownCityId) {
        cityRepository.findByName(name)
                .filter(other -> !other.getId().equals(ownCityId))
                .ifPresent(other -> {
                    throw new ForbiddenException(Error.CITY_NAME_TAKEN);
                });
    }

    private City createCity(String name) {
        City city = new City();
        city.setName(name);
        city.setActive(true);
        city.setCreatedAt(OffsetDateTime.now(clock));
        return city;
    }

    // Payee name and IBAN stay empty until an admin sets them for this city
    private static Organisation createOrganisation(City city) {
        Organisation organisation = new Organisation();
        organisation.setCity(city);
        return organisation;
    }

    private void recordInAuditLog(AuditActionEnum action, City city, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.CITY, city.getId(), city.getName())
                .details(details)
                .city(city));
    }

    private City getValidCityBy(Long cityId) {
        return cityRepository.findById(cityId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // Without an active city a new member would have no home city to get
    private void validateAnotherActiveCityExists(City city) {
        boolean otherActiveCityExists = cityRepository.findAllActiveForUpdate().stream()
                .anyMatch(active -> !active.getId().equals(city.getId()));
        if (!otherActiveCityExists) {
            throw new ForbiddenException(Error.LAST_ACTIVE_CITY);
        }
    }
}
