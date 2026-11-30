package ee.revkassa.infrastructure.mail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class LoggingMailerTest {

    @Test
    void send_writesWholeEmailToLogSoDevelopersCanOpenLinks(CapturedOutput output) {
        new LoggingMailer().send(new MailMessage("liige@example.org", "Parooli määramine", "Ava link: http://localhost:5173/x"));

        assertThat(output)
                .contains("Email NOT sent")
                .contains("To: liige@example.org")
                .contains("Subject: Parooli määramine")
                .contains("Ava link: http://localhost:5173/x");
    }

    @Test
    void send_withHtml_savesPreviewFileWithCrestEmbedded(@TempDir Path previewFolder, CapturedOutput output) throws Exception {
        new LoggingMailer(previewFolder).send(new MailMessage("liige@example.org", "RevKassa: määra oma parool", "Tekst",
                "<html><body><img src=\"cid:crest\"></body></html>"));

        List<Path> files;
        try (Stream<Path> listing = Files.list(previewFolder)) {
            files = listing.toList();
        }
        assertThat(files).singleElement().satisfies(file -> {
            assertThat(file.getFileName().toString()).endsWith("-RevKassa-määra-oma-parool.html");
            assertThat(Files.readString(file)).contains("src=\"data:image/png;base64,").doesNotContain("cid:crest");
        });
        assertThat(output).contains("HTML version of the email saved for preview: " + files.getFirst().toAbsolutePath());
    }

    @Test
    void send_withoutHtml_savesNoFile(@TempDir Path previewFolder) throws Exception {
        new LoggingMailer(previewFolder).send(new MailMessage("liige@example.org", "Teema", "Tekst"));

        try (Stream<Path> listing = Files.list(previewFolder)) {
            assertThat(listing).isEmpty();
        }
    }
}
