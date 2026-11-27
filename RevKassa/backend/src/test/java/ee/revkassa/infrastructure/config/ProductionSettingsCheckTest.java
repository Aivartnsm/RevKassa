package ee.revkassa.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.annotation.UserConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B21: production refuses to start half configured, and says what is missing without printing any value.
 */
class ProductionSettingsCheckTest {

    private static final String[] COMPLETE = {
            "SPRING_DATASOURCE_PASSWORD=db-secret-never-printed",
            "revkassa.app-url=https://kassa.example.ee",
            "spring.mail.host=smtp.example.ee",
            "spring.mail.username=kassa@example.ee",
            "spring.mail.password=smtp-secret-never-printed",
            "revkassa.mail.from=RevKassa <kassa@example.ee>",
            "revkassa.secure-cookies=true"
    };

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
            .withConfiguration(UserConfigurations.of(ProductionSettingsCheck.class));

    @Test
    void completeSettings_start() {
        contextRunner.withPropertyValues(COMPLETE).run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void nothingSet_failsListingEveryMissingSetting() {
        contextRunner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().message()
                    .contains("SPRING_DATASOURCE_PASSWORD", "REVKASSA_APP_URL", "SPRING_MAIL_HOST", "SPRING_MAIL_USERNAME", "SPRING_MAIL_PASSWORD",
                            "REVKASSA_MAIL_FROM", "revkassa.secure-cookies");
        });
    }

    @Test
    void plainHttpOrLocalhostAddress_fails() {
        for (String url : new String[]{"http://kassa.example.ee", "https://localhost:5173"}) {
            contextRunner.withPropertyValues(COMPLETE).withPropertyValues("revkassa.app-url=" + url).run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).rootCause().message()
                        .contains("REVKASSA_APP_URL").doesNotContain("smtp-secret-never-printed")
                        .doesNotContain("db-secret-never-printed");
            });
        }
    }

    @Test
    void withoutProdProfile_nothingIsChecked() {
        new ApplicationContextRunner().withConfiguration(UserConfigurations.of(ProductionSettingsCheck.class))
                .run(context -> assertThat(context).hasNotFailed());
    }
}
