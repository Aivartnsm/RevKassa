package ee.revkassa.infrastructure.image;

import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Shrinks an uploaded picture to fit a square, keeping its shape. A picture with transparency (a bottle cut out of
 * its background) stays PNG so it sits on the tile's colour; every other picture becomes JPEG. Anything Java cannot
 * read as a picture is refused, and the size is checked before the pixels are decoded, so a small file that claims
 * to be a huge picture cannot use up the memory.
 */
public final class ImageResizer {

    public static final String JPEG = "image/jpeg";
    public static final String PNG = "image/png";

    private static final long MAX_SOURCE_PIXELS = 16_000_000L;
    private static final float JPEG_QUALITY = 0.85f;

    private ImageResizer() {
    }

    public record ResizedImage(String contentType, byte[] data) {
    }

    public static ResizedImage resize(byte[] source, int maxSide) {
        BufferedImage original = read(source);
        BufferedImage resized = scaleToFit(original, maxSide);
        try {
            return resized.getColorModel().hasAlpha()
                    ? new ResizedImage(PNG, writePng(resized))
                    : new ResizedImage(JPEG, writeJpeg(resized));
        } catch (IOException e) {
            throw new IllegalStateException("Picture could not be encoded", e);
        }
    }

    private static BufferedImage read(byte[] source) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
            if (readers == null || !readers.hasNext()) {
                throw new BadRequestException(Error.IMAGE_INVALID);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > MAX_SOURCE_PIXELS) {
                    throw new BadRequestException(Error.IMAGE_INVALID);
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BadRequestException badRequest) {
                throw badRequest;
            }
            throw new BadRequestException(Error.IMAGE_INVALID);
        }
    }

    // Halves the picture in steps, then the last step to the exact size: smoother than one big bilinear step
    private static BufferedImage scaleToFit(BufferedImage original, int maxSide) {
        boolean hasAlpha = original.getColorModel().hasAlpha();
        double scale = Math.min(1.0, (double) maxSide / Math.max(original.getWidth(), original.getHeight()));
        int targetWidth = Math.max(1, (int) Math.round(original.getWidth() * scale));
        int targetHeight = Math.max(1, (int) Math.round(original.getHeight() * scale));
        BufferedImage current = copy(original, original.getWidth(), original.getHeight(), hasAlpha);
        while (current.getWidth() / 2 >= targetWidth && current.getHeight() / 2 >= targetHeight) {
            current = copy(current, current.getWidth() / 2, current.getHeight() / 2, hasAlpha);
        }
        return copy(current, targetWidth, targetHeight, hasAlpha);
    }

    private static BufferedImage copy(BufferedImage source, int width, int height, boolean hasAlpha) {
        BufferedImage target = new BufferedImage(width, height, hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private static byte[] writePng(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static byte[] writeJpeg(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return output.toByteArray();
    }
}
