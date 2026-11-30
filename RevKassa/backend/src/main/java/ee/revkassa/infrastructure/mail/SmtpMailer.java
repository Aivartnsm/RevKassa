package ee.revkassa.infrastructure.mail;

import ee.revkassa.infrastructure.config.RevkassaProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;

/**
 * Sends email through the SMTP server from spring.mail.* (password from env SPRING_MAIL_PASSWORD). A message with an
 * HTML body goes out as multipart: plain text and HTML alternatives, with the coat of arms attached inline.
 * Logs neither the recipient address nor the body: bodies can hold one-time password links.
 */
@Slf4j
public class SmtpMailer implements Mailer {

    private static final String PNG = "image/png";

    private final JavaMailSender mailSender;
    private final RevkassaProperties.Mail settings;

    public SmtpMailer(JavaMailSender mailSender, RevkassaProperties.Mail settings) {
        this.mailSender = mailSender;
        this.settings = settings;
    }

    @Override
    public void send(MailMessage message) {
        try {
            if (message.hasHtml()) {
                mailSender.send(toMimeMessage(message));
            } else {
                mailSender.send(toSimpleMailMessage(message));
            }
        } catch (MailException | MessagingException e) {
            log.warn("Email sending failed: subject='{}', reason={}", message.subject(), e.getClass().getSimpleName());
            throw new MailSendFailedException("Email could not be sent: " + e.getClass().getSimpleName(), e);
        }
    }

    private MimeMessage toMimeMessage(MailMessage message) throws MessagingException {
        MimeMessage mime = mailSender.createMimeMessage();
        MimeMessageHelper helper =
                new MimeMessageHelper(mime, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, StandardCharsets.UTF_8.name());
        helper.setFrom(settings.from());
        if (hasText(settings.replyTo())) {
            helper.setReplyTo(settings.replyTo());
        }
        helper.setTo(message.to());
        helper.setSubject(message.subject());
        helper.setText(message.body(), message.htmlBody());
        // Inline parts must come after the text
        helper.addInline(MailTemplates.CREST_CONTENT_ID, new ClassPathResource(MailTemplates.CREST_RESOURCE), PNG);
        return mime;
    }

    private SimpleMailMessage toSimpleMailMessage(MailMessage message) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(settings.from());
        if (hasText(settings.replyTo())) {
            mail.setReplyTo(settings.replyTo());
        }
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.body());
        return mail;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
