package ee.revkassa.infrastructure.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

/**
 * Development sender: without spring.mail.host emails are written to the log instead, so password links can be
 * copied from there. The HTML version is saved as a file that can be opened in a browser to review the design (the
 * path is in the log). Never use it in production: the log and the files would then contain one-time links.
 */
@Slf4j
public class LoggingMailer implements Mailer {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final int MAX_SUBJECT_IN_FILE_NAME = 40;

    private final Path previewFolder;

    public LoggingMailer() {
        this(Path.of(System.getProperty("java.io.tmpdir"), "revkassa-mail"));
    }

    public LoggingMailer(Path previewFolder) {
        this.previewFolder = previewFolder;
    }

    @Override
    public void send(MailMessage message) {
        log.info("""
                Email NOT sent (no spring.mail.host), written to log instead:
                To: {}
                Subject: {}

                {}""", message.to(), message.subject(), message.body());
        if (message.hasHtml()) {
            saveHtmlPreview(message);
        }
    }

    // A preview must never stop the app: a failure is only logged
    private void saveHtmlPreview(MailMessage message) {
        try {
            Files.createDirectories(previewFolder);
            Path file = previewFolder.resolve(fileNameFor(message));
            Files.writeString(file, withCrestEmbedded(message.htmlBody()), StandardCharsets.UTF_8);
            log.info("HTML version of the email saved for preview: {}", file.toAbsolutePath());
        } catch (IOException e) {
            log.warn("HTML email preview not saved: {}", e.getMessage());
        }
    }

    private static String fileNameFor(MailMessage message) {
        String subject = message.subject().replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("(^-|-$)", "");
        subject = subject.substring(0, Math.min(subject.length(), MAX_SUBJECT_IN_FILE_NAME));
        return LocalDateTime.now().format(FILE_TIME) + "-" + subject + ".html";
    }

    // A browser cannot resolve cid: links, so the coat of arms goes into the file itself
    private static String withCrestEmbedded(String html) throws IOException {
        byte[] crest = new ClassPathResource(MailTemplates.CREST_RESOURCE).getContentAsByteArray();
        String dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(crest);
        return html.replace("cid:" + MailTemplates.CREST_CONTENT_ID, dataUri);
    }
}
