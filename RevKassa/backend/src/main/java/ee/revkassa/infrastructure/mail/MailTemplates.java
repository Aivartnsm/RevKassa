package ee.revkassa.infrastructure.mail;

import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Builds emails from the templates in src/main/resources/mail/: &lt;name&gt;.txt (plain text) and &lt;name&gt;.html
 * (branded, uses layout.html). All wording lives in the templates; services only pass the variables. Templates are
 * part of the code on purpose and cannot be edited in the app: they carry one-time password links and payment details.
 * Every template also gets organisationName (from the database, may be null) and appUrl.
 */
@Component
@RequiredArgsConstructor
public class MailTemplates {

    /** The coat of arms, attached to every HTML email; layout.html shows it as src="cid:crest". */
    public static final String CREST_CONTENT_ID = "crest";
    public static final String CREST_RESOURCE = "mail/crest.png";

    private static final String TEMPLATE_FOLDER = "mail/";
    private static final Locale ESTONIAN = Locale.forLanguageTag("et");

    private final TemplateEngine htmlEngine = createEngine(TemplateMode.HTML, ".html");
    private final TemplateEngine textEngine = createEngine(TemplateMode.TEXT, ".txt");
    private final OrganisationRepository organisationRepository;
    private final RevkassaProperties properties;

    public MailMessage render(String to, String subject, String templateName, Map<String, Object> variables) {
        Context context = new Context(ESTONIAN, withCommonVariables(variables));
        return new MailMessage(to, subject,
                normalizeLineEndings(textEngine.process(templateName, context)),
                normalizeLineEndings(htmlEngine.process(templateName, context)));
    }

    private static TemplateEngine createEngine(TemplateMode mode, String suffix) {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix(TEMPLATE_FOLDER);
        resolver.setSuffix(suffix);
        resolver.setTemplateMode(mode);
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        TemplateEngine engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    private Map<String, Object> withCommonVariables(Map<String, Object> variables) {
        Map<String, Object> all = new HashMap<>(variables);
        all.put("organisationName", organisationRepository.findById(Organisation.ID).map(Organisation::getName).orElse(null));
        all.put("appUrl", properties.appUrl().replaceAll("/+$", ""));
        return all;
    }

    // A Windows checkout may turn the template files into CRLF; emails and the tests expect plain \n
    private static String normalizeLineEndings(String text) {
        return text.replace("\r\n", "\n");
    }
}
