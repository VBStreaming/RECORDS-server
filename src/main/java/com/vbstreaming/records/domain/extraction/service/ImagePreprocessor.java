package com.vbstreaming.records.domain.extraction.service;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.vbstreaming.records.global.exception.Errors;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.stereotype.Component;

@Component
public class ImagePreprocessor {
    static final int MAX_BYTES = 5 * 1024 * 1024;
    static final int MAX_PIXELS = 20_000_000;
    static final int MAX_EDGE = 2048;

    static {
        ImageIO.scanForPlugins();
    }

    public byte[] prepare(byte[] bytes, String contentType) {
        if (bytes.length == 0 || bytes.length > MAX_BYTES || !java.util.Set.of("image/jpeg", "image/png", "image/webp").contains(contentType)) {
            throw Errors.invalidImage();
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw Errors.invalidImage();
            var readers = ImageIO.getImageReaders(input);
            ImageReader reader = readers.hasNext() ? readers.next() : null;
            if (reader == null) throw Errors.invalidImage();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toUpperCase(java.util.Locale.ROOT);
                if (!java.util.Set.of("JPEG", "PNG", "WEBP").contains(format)) throw Errors.invalidImage();
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) throw Errors.invalidImage();
                BufferedImage source = orient(reader.read(0), "JPEG".equals(format) ? orientation(bytes) : 1);
                if (source == null) throw Errors.invalidImage();
                int width = source.getWidth();
                int height = source.getHeight();
                double scale = Math.min(1d, MAX_EDGE / (double) Math.max(width, height));
                int targetWidth = Math.max(1, (int) Math.round(width * scale));
                int targetHeight = Math.max(1, (int) Math.round(height * scale));
                BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = target.createGraphics();
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
                graphics.dispose();
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
                    ImageWriter writer = ImageIO.getImageWritersByFormatName("JPEG").hasNext()
                            ? ImageIO.getImageWritersByFormatName("JPEG").next() : null;
                    if (writer == null) throw Errors.invalidImage();
                    try {
                        writer.setOutput(imageOutput);
                        ImageWriteParam params = writer.getDefaultWriteParam();
                        params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                        params.setCompressionQuality(0.85f);
                        writer.write(null, new javax.imageio.IIOImage(target, null, null), params);
                    } finally {
                        writer.dispose();
                    }
                }
                return output.toByteArray();
            } finally { reader.dispose(); }
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof com.vbstreaming.records.global.exception.ApplicationException app) throw app;
            throw Errors.invalidImage();
        }
    }

    private static int orientation(byte[] bytes) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(bytes));
            ExifIFD0Directory exif = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            Integer value = exif == null ? null : exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            return value == null || value < 1 || value > 8 ? 1 : value;
        } catch (Exception ignored) {
            return 1;
        }
    }

    static BufferedImage orient(BufferedImage source, int orientation) {
        if (orientation == 1) return source;
        int width = source.getWidth();
        int height = source.getHeight();
        boolean swapsDimensions = orientation >= 5;
        BufferedImage target = new BufferedImage(swapsDimensions ? height : width,
                swapsDimensions ? width : height, BufferedImage.TYPE_INT_RGB);
        AffineTransform transform = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
            default -> new AffineTransform();
        };
        Graphics2D graphics = target.createGraphics();
        graphics.drawImage(source, transform, null);
        graphics.dispose();
        return target;
    }
}
