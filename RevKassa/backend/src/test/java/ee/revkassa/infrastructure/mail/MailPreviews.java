package ee.revkassa.infrastructure.mail;

import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import ee.revkassa.service.InvoiceEmail;
import ee.revkassa.service.InvoiceLine;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Renders every email with sample data into HTML files that open in a browser (or IntelliJ's preview), with the
 * layout and the coat of arms. The template files in src/main/resources/mail/ alone cannot show that: the layout is
 * added only when an email is built. Run: ./gradlew mailPreviews, then open build/mail-previews/*.html.
 */
public final class MailPreviews {

    private static final String LINK = "https://kassa.revelia.ee/set-password?token=Qm9vdHN0cmFwLVBhc3MtOTF4LXRva2Vu";

    private MailPreviews() {
    }

    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args.length > 0 ? args[0] : "build/mail-previews");
        Files.createDirectories(folder);
        MailTemplates templates = new MailTemplates(sampleOrganisationRepository(), new RevkassaProperties(
                "https://kassa.revelia.ee", new RevkassaProperties.Mail("kassa@revelia.ee", null), new RevkassaProperties.Invoice(14), new RevkassaProperties.Claim(21)));

        write(folder, "password-invite", templates.render("rasmus@example.org", "RevKassa: määra oma parool", "password-invite",
                Map.of("name", "Rasmus Pärn", "link", LINK)));
        write(folder, "password-reset", templates.render("mari@example.org", "RevKassa: parooli lähtestamine", "password-reset",
                Map.of("name", "Mari Tamm", "link", LINK)));
        write(folder, "iban-changed", templates.render("jaan@example.org", "RevKassa: ühingu IBAN muudeti", "iban-changed",
                Map.of("name", "Jaan Saar", "changedBy", "Mari Tamm", "changedAt", "30.11.2026 16:40",
                        "oldIban", "EE38 2200 2210 2014 5685", "newIban", "EE47 1000 0010 2014 5685", "payeeName", "MTÜ Revelia",
                        "cityName", "Tallinn")));
        InvoiceEmail invoice = sampleInvoice();
        write(folder, "invoice", templates.render(invoice.to(), invoice.subject(), "invoice", invoice.variables()));
    }

    private static void write(Path folder, String name, MailMessage message) throws IOException {
        Path file = folder.resolve(name + ".html");
        Files.writeString(file, MailTemplates.withCrestEmbedded(message.htmlBody()), StandardCharsets.UTF_8);
        Files.writeString(folder.resolve(name + ".txt"), message.subject() + "\n\n" + message.body(), StandardCharsets.UTF_8);
        System.out.println("Email preview: " + file.toAbsolutePath());
    }

    // Only findNames is called: the organisation name for the footer
    private static OrganisationRepository sampleOrganisationRepository() {
        return (OrganisationRepository) Proxy.newProxyInstance(MailPreviews.class.getClassLoader(),
                new Class<?>[]{OrganisationRepository.class},
                (proxy, method, methodArgs) -> "findNames".equals(method.getName()) ? List.of("MTÜ Revelia") : null);
    }

    private static InvoiceEmail sampleInvoice() {
        List<InvoiceLine> lines = List.of(
                new InvoiceLine("Liikmemaks · osaliselt tasutud", LocalDate.parse("2026-11-22"), 500),
                new InvoiceLine("Jõulupidu 2026", LocalDate.parse("2026-12-20"), 1500),
                new InvoiceLine("Baar · november 2026", null, 740));
        return new InvoiceEmail("kaspar@example.org", "Kaspar Kask", "2026-0004", 2740, LocalDate.parse("2026-12-14"),
                "MTÜ Revelia", "EE382200221020145685", lines);
    }
}
