package ee.revkassa.infrastructure.mail;

/**
 * One email to one recipient. Sender and reply-to come from settings (revkassa.mail.*).
 * body is the plain text version, always present. htmlBody is the branded version from MailTemplates; when it is set,
 * the email goes out as HTML with the plain text as alternative and the coat of arms attached inline.
 */
public record MailMessage(String to, String subject, String body, String htmlBody) {

    public MailMessage(String to, String subject, String body) {
        this(to, subject, body, null);
    }

    public boolean hasHtml() {
        return htmlBody != null;
    }
}
