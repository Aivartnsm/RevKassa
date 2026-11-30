package ee.revkassa.infrastructure.mail;

import ee.revkassa.infrastructure.config.RevkassaProperties;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SmtpMailerTest {

    private static final MailMessage MESSAGE =
            new MailMessage("liige@example.org", "Parooli määramine", "Ava link: https://kassa.example.org/set-password?token=secret");

    private final JavaMailSender mailSender = mock(JavaMailSender.class);

    @Test
    void send_buildsPlainTextMessageWithSenderAndReplyTo() {
        new SmtpMailer(mailSender, new RevkassaProperties.Mail("kassa@example.org", "juhatus@example.org")).send(MESSAGE);

        SimpleMailMessage sent = capturedMessage();
        assertThat(sent.getFrom()).isEqualTo("kassa@example.org");
        assertThat(sent.getReplyTo()).isEqualTo("juhatus@example.org");
        assertThat(sent.getTo()).containsExactly("liige@example.org");
        assertThat(sent.getSubject()).isEqualTo("Parooli määramine");
        assertThat(sent.getText()).isEqualTo(MESSAGE.body());
    }

    @Test
    void send_withoutReplyTo_leavesItOut() {
        new SmtpMailer(mailSender, new RevkassaProperties.Mail("kassa@example.org", " ")).send(MESSAGE);

        assertThat(capturedMessage().getReplyTo()).isNull();
    }

    @Test
    void send_serverFailure_throwsMailSendFailedWithoutBodyOrAddress() {
        doThrow(new MailSendException("Connection refused")).when(mailSender).send(any(SimpleMailMessage.class));
        SmtpMailer mailer = new SmtpMailer(mailSender, new RevkassaProperties.Mail("kassa@example.org", null));

        assertThatThrownBy(() -> mailer.send(MESSAGE))
                .isInstanceOf(MailSendFailedException.class)
                .satisfies(e -> assertThat(((MailSendFailedException) e).getReason())
                        .contains("MailSendException")
                        .doesNotContain("token=secret")
                        .doesNotContain("liige@example.org"));
    }

    @Test
    void send_withHtml_sendsTextAndHtmlWithCrestInline() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        MailMessage message = new MailMessage("liige@example.org", "Parooli määramine", "Tekst: link",
                "<html><body><img src=\"cid:crest\">HTML: link</body></html>");

        new SmtpMailer(mailSender, new RevkassaProperties.Mail("kassa@example.org", "juhatus@example.org")).send(message);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        MimeMessage sent = captor.getValue();
        assertThat(sent.getFrom()[0].toString()).isEqualTo("kassa@example.org");
        assertThat(sent.getReplyTo()[0].toString()).isEqualTo("juhatus@example.org");
        assertThat(sent.getAllRecipients()[0].toString()).isEqualTo("liige@example.org");
        assertThat(sent.getSubject()).isEqualTo("Parooli määramine");
        String raw = rawContent(sent);
        assertThat(raw)
                .contains("text/plain").contains("Tekst: link")
                .contains("text/html").contains("HTML: link")
                .contains("image/png").contains("Content-ID: <crest>");
    }

    private static String rawContent(MimeMessage message) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        message.writeTo(out);
        return out.toString(StandardCharsets.UTF_8);
    }

    private SimpleMailMessage capturedMessage() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }
}
