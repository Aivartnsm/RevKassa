package ee.revkassa.service;

import ee.revkassa.controller.common.dto.CityBalanceDto;
import ee.revkassa.controller.common.dto.MemberSessionDto;
import ee.revkassa.controller.common.dto.PermissionDto;
import ee.revkassa.infrastructure.security.AdminRights;
import ee.revkassa.infrastructure.security.AdminRightsService;
import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.city.CityRepository;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberMapper;
import ee.revkassa.persistence.memberbalance.CityBalance;
import ee.revkassa.persistence.memberbalance.MemberBalanceRepository;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What the app shows about the logged-in member, the same after login and from GET /api/me. Called inside the
 * caller's transaction.
 */
@Service
@RequiredArgsConstructor
public class MemberSessionService {

    private final MemberMapper memberMapper;
    private final MemberBalanceRepository memberBalanceRepository;
    private final ValveService valveService;
    private final AdminRightsService adminRightsService;
    private final CityRepository cityRepository;

    MemberSessionDto toMemberSessionDto(Member member, LoginMethodEnum loginMethod, Optional<City> deviceCity) {
        City currentCity = deviceCity.orElseGet(member::getHomeCity);
        MemberSessionDto dto = memberMapper.toMemberSessionDto(member, loginMethod);
        dto.setBalanceCents(memberBalanceRepository.findBalanceCents(member.getId(), currentCity.getId()));
        dto.setBalances(balancesOf(member, currentCity));
        dto.setValveAllowed(valveService.isAllowed(member, currentCity));
        dto.setPermissions(permissionsOf(new MemberPrincipal(member.getId(), loginMethod)));
        dto.setDeviceCityId(deviceCity.map(City::getId).orElse(null));
        return dto;
    }

    private List<CityBalanceDto> balancesOf(Member member, City currentCity) {
        List<CityBalance> balances = new ArrayList<>(memberBalanceRepository.findMemberBalances(member.getId()));
        addIfMissing(balances, currentCity);
        addIfMissing(balances, member.getHomeCity());
        Long homeCityId = member.getHomeCity().getId();
        // A stable sort: the others stay in name order
        return balances.stream()
                .sorted((one, two) -> Boolean.compare(isIn(two, homeCityId), isIn(one, homeCityId)))
                .map(balance -> new CityBalanceDto(balance.city().getId(), balance.city().getName(), balance.balanceCents()))
                .toList();
    }

    private List<PermissionDto> permissionsOf(MemberPrincipal principal) {
        AdminRights rights = adminRightsService.rightsOf(principal);
        if (rights.isEmpty()) {
            return List.of();
        }
        List<Long> cityIds = cityRepository.findAllCities().stream().map(City::getId).toList();
        return Arrays.stream(AdminPageEnum.values())
                .flatMap(page -> Arrays.stream(PermissionLevelEnum.values())
                        .map(level -> toPermissionDto(rights, page, level, cityIds)))
                .filter(permission -> !permission.getCityIds().isEmpty())
                .toList();
    }

    private static PermissionDto toPermissionDto(AdminRights rights, AdminPageEnum page, PermissionLevelEnum level,
                                                 List<Long> cityIds) {
        List<AdminPageEnum> pages = List.of(page);
        return new PermissionDto(page, level, rights.allowInEveryCity(pages, level),
                cityIds.stream().filter(cityId -> rights.allowIn(cityId, pages, level)).toList());
    }

    private static void addIfMissing(List<CityBalance> balances, City city) {
        if (balances.stream().noneMatch(balance -> isIn(balance, city.getId()))) {
            balances.add(new CityBalance(city, 0L));
        }
    }

    private static boolean isIn(CityBalance balance, Long cityId) {
        return balance.city().getId().equals(cityId);
    }
}
