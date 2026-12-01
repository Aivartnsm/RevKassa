package ee.revkassa.testdata;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

import java.util.Optional;

/**
 * Removes the activity log lines a test class left behind. Most are rolled back with the test, but a failed login is
 * logged in a transaction of its own (and some tests commit on purpose), so without this the shared development
 * database would fill with test lines. Registered for every test class in META-INF/spring.factories.
 */
public class AuditLogCleanupListener extends AbstractTestExecutionListener {

    private static final String LAST_ID = AuditLogCleanupListener.class.getName() + ".lastId";

    @Override
    public void beforeTestClass(TestContext testContext) {
        jdbcTemplateOf(testContext).ifPresent(jdbc ->
                testContext.setAttribute(LAST_ID, jdbc.queryForObject("select coalesce(max(id), 0) from audit_log", Long.class)));
    }

    @Override
    public void afterTestClass(TestContext testContext) {
        Object lastId = testContext.getAttribute(LAST_ID);
        if (lastId != null) {
            jdbcTemplateOf(testContext).ifPresent(jdbc -> jdbc.update("delete from audit_log where id > ?", lastId));
        }
    }

    // Only tests whose context has a database: a web slice test (@WebMvcTest) has none
    private static Optional<JdbcTemplate> jdbcTemplateOf(TestContext testContext) {
        return Optional.ofNullable(testContext.getApplicationContext().getBeanProvider(JdbcTemplate.class).getIfAvailable());
    }

    // After Spring's own listeners (transactions, SQL scripts)
    @Override
    public int getOrder() {
        return LOWEST_PRECEDENCE;
    }
}
