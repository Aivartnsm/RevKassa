package ee.revkassa.infrastructure.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Production must not start half configured (B21): it needs the database password, email over SMTP (password links)
 * with links to the public HTTPS address, and Secure cookies. Runs before any other bean is created, so a missing
 * setting is reported here in one list instead of as a database or mail error later. Values are never logged.
 */
@Slf4j
@Component
@Profile("prod")
public class ProductionSettingsCheck implements BeanFactoryPostProcessor, EnvironmentAware {

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problems = new ArrayList<>();
        requireText("SPRING_DATASOURCE_PASSWORD", "SPRING_DATASOURCE_PASSWORD", problems);
        String appUrl = environment.getProperty("revkassa.app-url", "");
        if (!appUrl.startsWith("https://") || appUrl.contains("localhost")) {
            problems.add("REVKASSA_APP_URL must be the public https:// address");
        }
        requireText("spring.mail.host", "SPRING_MAIL_HOST", problems);
        requireText("spring.mail.username", "SPRING_MAIL_USERNAME", problems);
        requireText("spring.mail.password", "SPRING_MAIL_PASSWORD", problems);
        requireText("revkassa.mail.from", "REVKASSA_MAIL_FROM", problems);
        if (!environment.getProperty("revkassa.secure-cookies", Boolean.class, false)) {
            problems.add("revkassa.secure-cookies must be true");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Production settings are incomplete: " + problems);
        }
        log.info("Production settings checked: public address {}", appUrl);
    }

    private void requireText(String property, String envVar, List<String> problems) {
        String value = environment.getProperty(property);
        if (value == null || value.isBlank()) {
            problems.add(envVar + " is not set");
        }
    }
}
