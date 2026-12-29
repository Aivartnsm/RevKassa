package ee.revkassa.persistence.member;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// The treasurer's rules about a member (docs/LAEKURI-TABEL.md 9)
class MemberTest {

    private static final LocalDate LAST_DAY = LocalDate.of(2030, 6, 15);

    @ParameterizedTest
    @CsvSource({
            // unit, deceased, resigned, in the active convent, in the alumni
            "ACTIVE, false, false, true, false",
            "ALUMNI, false, false, false, true",
            "ACTIVE, true, false, false, false",
            "ACTIVE, false, true, false, false",
            "ALUMNI, true, false, false, false",
            "ALUMNI, false, true, false, false",
            ", false, false, false, false"
    })
    void belongsTo_onlyAliveAndNotResignedMembersOfTheUnit(MainUnitEnum unit, boolean deceased, boolean resigned,
                                                           boolean active, boolean alumni) {
        Member member = new Member();
        member.setMainUnit(unit);
        member.setDeceased(deceased);
        member.setResigned(resigned);

        assertThat(member.belongsTo(MainUnitEnum.ACTIVE)).isEqualTo(active);
        assertThat(member.belongsTo(MainUnitEnum.ALUMNI)).isEqualTo(alumni);
    }

    @Test
    void exemption_holdsThroughItsLastDay() {
        Member member = new Member();
        member.setDuesExemptUntil(LAST_DAY);

        assertThat(member.isDuesExemptOn(LAST_DAY.minusDays(1))).isTrue();
        assertThat(member.isDuesExemptOn(LAST_DAY)).isTrue();
        assertThat(member.isDuesExemptOn(LAST_DAY.plusDays(1))).isFalse();
        // The two exemptions are separate
        assertThat(member.isRepartExemptOn(LAST_DAY)).isFalse();
    }

    @Test
    void repartExemption_withoutEnd_alwaysHolds_andNoneNeverDoes() {
        Member member = new Member();
        assertThat(member.isRepartExemptOn(LAST_DAY)).isFalse();

        member.setRepartExemptUntil(Member.UNLIMITED);

        assertThat(member.isRepartExemptOn(LocalDate.of(2999, 1, 1))).isTrue();
        assertThat(member.isDuesExemptOn(LAST_DAY)).isFalse();
    }
}
