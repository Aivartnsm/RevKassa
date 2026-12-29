package ee.revkassa.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * App settings that emails need (B25): link base, sender and invoice due days, and the days a claim is due in (B57). Env vars: REVKASSA_APP_URL,
 * REVKASSA_MAIL_FROM, REVKASSA_MAIL_REPLY_TO, REVKASSA_INVOICE_DUE_DAYS, REVKASSA_CLAIM_DUE_DAYS. The payee name and IBAN are in the database
 * (organisation, B39), set by an admin.
 * The email ones are required only when SMTP is on, see MailConfig.
 */
@ConfigurationProperties("revkassa")
public record RevkassaProperties(String appUrl, @DefaultValue Mail mail, @DefaultValue Invoice invoice,
                                 @DefaultValue Claim claim) {

    public record Mail(String from, String replyTo) {
    }

    public record Invoice(@DefaultValue("14") int dueDays) {
    }

    public record Claim(@DefaultValue("21") int dueDays) {

        public Claim {
            if (dueDays < 0) {
                throw new IllegalArgumentException("revkassa.claim.due-days must not be negative");
            }
        }
    }
}
