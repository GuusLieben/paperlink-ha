package org.paperlink.rcp.image;

import org.paperlink.rcp.protocol.Payloads;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Iterator;

public final class ImageEncoder {
    public static final int MAX_UPLOAD_SIZE = 8 * 1024 * 1024;
    private static final long MAX_INPUT_PIXELS = 25_000_000;
    private ImageEncoder() {}

    public record EncodedImage(byte[] data, int kind, byte[] preview) {}

    public static EncodedImage prepare(byte[] input, TagProfile profile, boolean color) {
        if (input.length > MAX_UPLOAD_SIZE) throw new IllegalArgumentException("File too large");
        try {
            return encode(read(input), profile, color);
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to decode or encode image", e);
        }
    }

    private static BufferedImage read(byte[] bytes) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (stream == null) throw new IllegalArgumentException("Invalid image");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("Unsupported image format");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_INPUT_PIXELS)
                    throw new IllegalArgumentException("Image exceeds pixel limit");
                return reader.read(0);
            } finally { reader.dispose(); }
        }
    }

    public static EncodedImage encode(BufferedImage source, TagProfile profile, boolean color) throws IOException {
        BufferedImage frame = rotate(fit(source, profile.width(), profile.height()), profile.rotation());
        int width = frame.getWidth(), height = frame.getHeight();
        int planeSize = width * height / 8;
        byte[] data = new byte[planeSize * (color ? 2 : 1)];
        if (color) encodeColor(frame, data, planeSize);
        else encodeMono(frame, data);
        BufferedImage preview = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int rgb = color && bit(data, planeSize, index) ? Color.RED.getRGB()
                        : bit(data, 0, index) ? Color.BLACK.getRGB() : Color.WHITE.getRGB();
                preview.setRGB(x, y, rgb);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(rotate(preview, (360 - profile.rotation()) % 360), "png", output))
            throw new IOException("PNG writer unavailable");
        return new EncodedImage(data, color ? Payloads.IMAGE_COLOR : Payloads.IMAGE_MONO, output.toByteArray());
    }

    private static BufferedImage fit(BufferedImage source, int width, int height) {
        double scale = Math.min((double) width / source.getWidth(), (double) height / source.getHeight());
        int w = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(source, (width - w) / 2, (height - h) / 2, w, h, null);
        } finally { graphics.dispose(); }
        return result;
    }

    // Rotation follows Pillow's counter-clockwise convention; 270 degrees is clockwise.
    private static BufferedImage rotate(BufferedImage source, int rotation) {
        int w = source.getWidth(), h = source.getHeight();
        BufferedImage result = new BufferedImage(rotation % 180 == 0 ? w : h,
                rotation % 180 == 0 ? h : w, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int rgb = source.getRGB(x, y);
            switch (rotation) {
                case 0 -> result.setRGB(x, y, rgb);
                case 90 -> result.setRGB(y, w - 1 - x, rgb);
                case 180 -> result.setRGB(w - 1 - x, h - 1 - y, rgb);
                case 270 -> result.setRGB(h - 1 - y, x, rgb);
                default -> throw new IllegalArgumentException("Invalid rotation");
            }
        }
        return result;
    }

    private static double luminance(int rgb) {
        return 0.299 * (rgb >> 16 & 255) + 0.587 * (rgb >> 8 & 255) + 0.114 * (rgb & 255);
    }

    private static void setBit(byte[] data, int offset, int index) {
        data[offset + index / 8] |= (byte) (0x80 >>> (index % 8));
    }

    private static boolean bit(byte[] data, int offset, int index) {
        return (data[offset + index / 8] & (0x80 >>> (index % 8))) != 0;
    }

    private static void encodeColor(BufferedImage image, byte[] data, int planeSize) {
        int width = image.getWidth();
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < width; x++) {
            int rgb = image.getRGB(x, y);
            int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
            int index = y * width + x;
            if (r > 100 && r > g * 1.5 && r > b * 1.5) setBit(data, planeSize, index);
            else if (luminance(rgb) < 128) setBit(data, 0, index);
        }
    }

    // Floyd–Steinberg dithering, with one row of accumulated error.
    private static void encodeMono(BufferedImage image, byte[] data) {
        int width = image.getWidth();
        double[] error = new double[width + 2];
        for (int y = 0; y < image.getHeight(); y++) {
            double[] next = new double[width + 2];
            for (int x = 0; x < width; x++) {
                double old = Math.max(0, Math.min(255, 255 - luminance(image.getRGB(x, y)) + error[x + 1]));
                int quantized = old >= 128 ? 255 : 0;
                if (quantized == 255) setBit(data, 0, y * width + x);
                double delta = old - quantized;
                error[x + 2] += delta * 7 / 16;
                next[x] += delta * 3 / 16;
                next[x + 1] += delta * 5 / 16;
                next[x + 2] += delta / 16;
            }
            error = next;
        }
    }
}
