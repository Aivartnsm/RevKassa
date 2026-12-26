package ee.revkassa.persistence.member;

import ee.revkassa.controller.admin.dashboard.dto.DebtorDto;
import ee.revkassa.controller.admin.member.dto.AdminMemberDto;
import ee.revkassa.controller.admin.member.dto.MemberCreateRequestDto;
import ee.revkassa.controller.admin.member.dto.MemberUpdateRequestDto;
import ee.revkassa.controller.common.dto.MemberSessionDto;
import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.persistence.memberbalance.Debtor;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.List;

@Mapper(componentModel = "spring")
public interface MemberMapper {

    @Mapping(source = "member.id", target = "memberId")
    @Mapping(source = "member.displayName", target = "displayName")
    @Mapping(source = "member.role", target = "role")
    @Mapping(target = "balanceCents", ignore = true)
    @Mapping(target = "balances", ignore = true)
    @Mapping(source = "loginMethod", target = "loginMethod")
    @Mapping(target = "valveAllowed", ignore = true)
    @Mapping(target = "permissions", ignore = true)
    @Mapping(source = "member.homeCity.id", target = "homeCityId")
    @Mapping(target = "deviceCityId", ignore = true)
    MemberSessionDto toMemberSessionDto(Member member, LoginMethodEnum loginMethod);

    @Mapping(source = "id", target = "memberId")
    @Mapping(source = "displayName", target = "displayName")
    @Mapping(source = "email", target = "email")
    @Mapping(source = "role", target = "role")
    @Mapping(source = "active", target = "active")
    @Mapping(source = "feeExempt", target = "feeExempt")
    @Mapping(source = "flatFeeClub", target = "flatFeeClub")
    @Mapping(source = "level.id", target = "levelId")
    @Mapping(source = "level.name", target = "levelName")
    @Mapping(source = "homeCity.id", target = "homeCityId")
    @Mapping(source = "homeCity.name", target = "homeCityName")
    @Mapping(target = "balanceCents", ignore = true)
    @Mapping(target = "roles", ignore = true)
    @Mapping(target = "passwordSet", expression = "java(member.getPasswordHash() != null)")
    @Mapping(source = "createdAt", target = "createdAt")
    @Mapping(source = "version", target = "version")
    AdminMemberDto toAdminMemberDto(Member member);

    @Mapping(source = "member.id", target = "memberId")
    @Mapping(source = "member.displayName", target = "name")
    @Mapping(target = "owedCents", expression = "java(-debtor.balanceCents())")
    @Mapping(source = "member.active", target = "active")
    DebtorDto toDebtorDto(Debtor debtor);

    List<DebtorDto> toDebtorDtos(List<Debtor> debtors);

    @Mapping(target = "id", ignore = true)
    @Mapping(source = "email", target = "email")
    @Mapping(source = "displayName", target = "displayName")
    @Mapping(target = "pinHmac", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    @Mapping(source = "role", target = "role")
    @Mapping(target = "active", ignore = true)
    @Mapping(source = "feeExempt", target = "feeExempt")
    @Mapping(target = "pinChangedAt", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "level", ignore = true)
    @Mapping(target = "homeCity", ignore = true)
    @Mapping(target = "flatFeeClub", expression = "java(Boolean.TRUE.equals(request.getFlatFeeClub()))")
    Member toMember(MemberCreateRequestDto request);

    @Mapping(target = "id", ignore = true)
    @Mapping(source = "email", target = "email")
    @Mapping(source = "displayName", target = "displayName")
    @Mapping(target = "pinHmac", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    @Mapping(source = "role", target = "role")
    @Mapping(source = "active", target = "active")
    @Mapping(source = "feeExempt", target = "feeExempt")
    @Mapping(target = "pinChangedAt", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "level", ignore = true)
    @Mapping(target = "homeCity", ignore = true)
    @Mapping(target = "flatFeeClub", ignore = true)
    void updateMember(MemberUpdateRequestDto request, @MappingTarget Member member);
}
