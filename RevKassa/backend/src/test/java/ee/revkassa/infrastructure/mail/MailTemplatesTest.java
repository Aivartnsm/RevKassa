package ee.revkassa.infrastructure.mail;

import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MailTemplatesTest {

    private static final String LINK = "https://kassa.example.org/set-password?token=abc_DEF-123";

    private final OrganisationRepository organisationRepository = mock(OrganisationRepository.class);
    private final MailTemplates mailTemplates = new MailTemplates(organisationRepository, new RevkassaProperties(
            "https://kassa.example.org/", new RevkassaProperties.Mail("kassa@example.org", null),
            new RevkassaProperties.Invoice(14)));

    @BeforeEach
    void organisationIsSetUp() {
        Organisation organisation = new Organisation();
        organisation.setName("MTÜ Revelia");
        when(organisationRepository.findById(Organisation.ID)).thenReturn(Optional.of(organisation));
    }

    @Test
    void invite_plainTextKeepsTheWordingAndLinkLine() {
        MailMessage email = render("password-invite", Map.of("name", "Mari Tamm", "link", LINK));

        assertThat(email.body()).isEqualTo("""
                Tere, Mari Tamm!

                Sulle on loodud RevKassa konto. Parooli määramiseks ava see link (kehtib 7 päeva):
                %s

                Seejärel saad sisse logida oma e-posti ja parooliga. Baaritahvlis saad edasi kasutada oma PIN-koodi.

                Kui sa seda kirja ei oodanud, võid selle lihtsalt kustutada.
                """.formatted(LINK));
    }

    @Test
    void invite_htmlHasButtonLinkCrestAndOrganisation() {
        MailMessage email = render("password-invite", Map.of("name", "Mari Tamm", "link", LINK));

        assertThat(email.to()).isEqualTo("mari@example.org");
        assertThat(email.subject()).isEqualTo("Teema");
        assertThat(email.htmlBody())
                .startsWith("<!DOCTYPE html>")
                .contains("Tere, Mari Tamm!")
                .contains("href=\"" + LINK + "\"")
                .contains(">Määra parool</a>")
                .contains("src=\"cid:" + MailTemplates.CREST_CONTENT_ID + "\"")
                .contains("MTÜ Revelia")
                .contains("kehtib <strong>7 päeva</strong>")
                .doesNotContain("th:text").doesNotContain("th:replace").doesNotContain("xmlns:th");
    }

    @Test
    void reset_plainTextKeepsTheWording() {
        MailMessage email = render("password-reset", Map.of("name", "Mari Tamm", "link", LINK));

        assertThat(email.body())
                .startsWith("Tere, Mari Tamm!\n")
                .contains("(kehtib 1 tund):\n" + LINK + "\n")
                .endsWith("sinu parool jääb samaks.\n");
        assertThat(email.htmlBody()).contains(">Määra uus parool</a>");
    }

    @Test
    void memberName_isEscapedInHtml() {
        MailMessage email = render("password-invite", Map.of("name", "<b>Mari & Co</b>", "link", LINK));

        assertThat(email.htmlBody())
                .contains("Tere, &lt;b&gt;Mari &amp; Co&lt;/b&gt;!")
                .doesNotContain("<b>Mari");
    }

    @Test
    void organisationNameNotSet_footerLeavesItOut() {
        when(organisationRepository.findById(Organisation.ID)).thenReturn(Optional.of(new Organisation()));

        MailMessage email = render("password-reset", Map.of("name", "Mari Tamm", "link", LINK));

        assertThat(email.htmlBody()).doesNotContain("MTÜ Revelia").doesNotContain("null");
    }

    @Test
    void appUrl_isGivenWithoutTrailingSlash() {
        MailMessage email = render("iban-changed", Map.of("name", "Jaan Saar", "changedBy", "Mari Tamm",
                "changedAt", "01.08.2026 10:00", "oldIban", "(puudus)", "newIban", "EE38 2200 2210 2014 5685",
                "payeeName", "MTÜ Revelia"));

        assertThat(email.htmlBody()).contains("href=\"https://kassa.example.org\"").contains(">Logi RevKassasse</a>");
        assertThat(email.body()).contains("Vana IBAN: (puudus)\nUus IBAN:  EE38 2200 2210 2014 5685\n");
    }

    @Test
    void invoice_htmlHasOneRowPerBalanceLine() {
        List<Map<String, Object>> lines = List.of(
                Map.of("date", "01.06.2030", "description", "Algsaldo", "amount", "0,00 €", "negative", false, "balance", true),
                Map.of("date", "02.06.2030", "description", "Õlu", "amount", "−3,00 €", "negative", true, "balance", false),
                Map.of("date", "15.06.2030", "description", "Lõppsaldo", "amount", "−3,00 €", "negative", true, "balance", true));
        MailMessage email = render("invoice", Map.of("memberName", "Mari Tamm", "number", "2030-0001", "amount", "3,00 €",
                "dueDate", "29.06.2030", "payeeName", "MTÜ Revelia", "iban", "EE38 2200 2210 2014 5685",
                "balanceLines", "LINES", "lines", lines));

        assertThat(email.body()).contains("Saldo muutused\nLINES\n").contains("Selgitus:  Arve 2030-0001\n");
        assertThat(email.htmlBody().split("<tr style=\"font-weight: bold;\">", -1)).hasSize(3);
        assertThat(email.htmlBody()).contains(">Õlu</td>").contains("color: #B3261E;").contains(">Ava RevKassa</a>");
    }

    private MailMessage render(String template, Map<String, Object> variables) {
        return mailTemplates.render("mari@example.org", "Teema", template, variables);
    }
}
