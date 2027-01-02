package ee.revkassa;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Skeem tuleb failidest docs/database/1_reset_database.sql + 2_create.sql (käivitatakse käsitsi).
@SpringBootTest
class DatabaseSchemaTests {

	private static final List<String> TABLES = List.of(
			"city",
			"member", "member_balance", "product", "product_image", "cash_movement", "event_mandatory_level", "club_fee", "purchase", "purchase_line", "payment", "member_favourite",
			"account_entry", "stock_movement", "membership_fee", "membership_charge", "invoice",
			"membership_level", "event", "event_level_fee", "event_participant", "event_budget_line",
			"trusted_device", "password_token", "organisation", "audit_log", "valve_level", "valve_report", "valve_report_line", "image_library",
			"role", "role_permission", "member_role",
			"claim", "receipt", "receipt_source", "sheet_import", "sheet_check");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void allTablesExist() {
		List<String> tables = jdbcTemplate.queryForList(
				"select table_name from information_schema.tables where table_schema = current_schema() and table_type = 'BASE TABLE'",
				String.class);

		assertThat(tables).containsExactlyInAnyOrderElementsOf(TABLES);
	}

	@Test
	void everyCityHasExactlyOneOrganisationRow() {
		assertThat(jdbcTemplate.queryForObject(
				"select count(*) from city c where (select count(*) from organisation o where o.city_id = c.id) <> 1",
				Integer.class)).isZero();
		assertThat(jdbcTemplate.queryForObject("select count(*) from organisation", Integer.class))
				.isEqualTo(jdbcTemplate.queryForObject("select count(*) from city", Integer.class));
	}

	@Test
	void fiveMembershipLevelsAreCreatedWithSchema() {
		List<String> levels = jdbcTemplate.queryForList(
				"select name from membership_level order by sort_order", String.class);

		assertThat(levels).startsWith("Täisliige", "Noorliige", "Vilistlane", "Toetajaliige", "Auliige");
	}

	@Test
	void treasurerStatusesAreLevelsWithTheirRules() {
		assertThat(jdbcTemplate.queryForList("select name || ' ' || pays_dues || ' ' || coalesce(repart_percent, 0) from membership_level "
				+ "where name in ('ksv!', 'b!vil!', 'lihtl!', 'reb!') order by sort_order", String.class))
				.containsExactly("ksv! true 100", "b!vil! true 100", "lihtl! false 50", "reb! false 0");
	}

}
