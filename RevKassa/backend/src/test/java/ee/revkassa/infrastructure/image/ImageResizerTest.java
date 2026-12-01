package ee.revkassa.infrastructure.image;

import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.image.ImageResizer.ResizedImage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * B49: a cut-out product picture loses its empty transparent edges before it is shrunk, whatever the format (RGBA PNG,
 * palette PNG, WebP); a picture without transparency is kept whole.
 */
class ImageResizerTest {

    @Test
    void transparentPng_isTrimmedToTheBottle() throws IOException {
        ResizedImage result = ImageResizer.resize(png(bottleWithMargins(BufferedImage.TYPE_INT_ARGB)), 480);

        assertThat(result.contentType()).isEqualTo(ImageResizer.PNG);
        assertThat(sizeOf(result)).isEqualTo("20x100");
    }

    @Test
    void palettePng_isTrimmedToo() throws IOException {
        ResizedImage result = ImageResizer.resize(resource("bottle-with-margins-palette.png"), 480);

        assertThat(result.contentType()).isEqualTo(ImageResizer.PNG);
        assertThat(sizeOf(result)).isEqualTo("20x100");
    }

    // The WebP has a faint speck (alpha 10) in a corner: a shadow like that does not count as the product
    @Test
    void webp_isReadAndTrimmed_ignoringAFaintSpeck() throws IOException {
        ResizedImage result = ImageResizer.resize(resource("bottle-with-margins.webp"), 480);

        assertThat(result.contentType()).isEqualTo(ImageResizer.PNG);
        assertThat(sizeOf(result)).isEqualTo("20x100");
    }

    @Test
    void trimmedPicture_isThenShrunkToTheMaximumSide() throws IOException {
        ResizedImage result = ImageResizer.resize(png(bottleWithMargins(BufferedImage.TYPE_INT_ARGB)), 50);

        assertThat(sizeOf(result)).isEqualTo("10x50");
    }

    @Test
    void pictureWithoutTransparency_isKeptWhole() throws IOException {
        ResizedImage result = ImageResizer.resize(png(bottleWithMargins(BufferedImage.TYPE_INT_RGB)), 480);

        assertThat(result.contentType()).isEqualTo(ImageResizer.JPEG);
        assertThat(sizeOf(result)).isEqualTo("60x120");
    }

    @Test
    void fullyTransparentPicture_isRefused() throws IOException {
        byte[] empty = png(new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB));

        assertThatThrownBy(() -> ImageResizer.resize(empty, 480)).isInstanceOf(BadRequestException.class);
    }

    // 60×120 with a 20×100 "bottle" at (20, 10); the rest is transparent (or white without alpha)
    private static BufferedImage bottleWithMargins(int type) {
        BufferedImage image = new BufferedImage(60, 120, type);
        Graphics2D graphics = image.createGraphics();
        if (type == BufferedImage.TYPE_INT_RGB) {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, 60, 120);
        }
        graphics.setColor(new Color(120, 70, 20));
        graphics.fillRect(20, 10, 20, 100);
        graphics.dispose();
        return image;
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream input = ImageResizerTest.class.getResourceAsStream("/images/" + name)) {
            return input.readAllBytes();
        }
    }

    private static String sizeOf(ResizedImage result) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(result.data()));
        return image.getWidth() + "x" + image.getHeight();
    }
}
