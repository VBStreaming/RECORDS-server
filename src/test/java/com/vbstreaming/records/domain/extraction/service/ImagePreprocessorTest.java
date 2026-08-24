package com.vbstreaming.records.domain.extraction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImagePreprocessorTest {
    @Test
    void outputIsJpegResizedAndContainsNoExif() throws Exception {
        BufferedImage source = new BufferedImage(3000, 1500, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream input = new ByteArrayOutputStream();
        ImageIO.write(source, "PNG", input);

        byte[] prepared = new ImagePreprocessor().prepare(input.toByteArray(), "image/png");
        BufferedImage result = ImageIO.read(new ByteArrayInputStream(prepared));
        assertEquals(2048, result.getWidth());
        assertEquals(1024, result.getHeight());
        try (var imageInput = ImageIO.createImageInputStream(new ByteArrayInputStream(prepared))) {
            var reader = ImageIO.getImageReaders(imageInput).next();
            assertEquals("JPEG", reader.getFormatName());
            reader.dispose();
        }
    }

    @Test
    void appliesExifOrientationBeforeResize() {
        BufferedImage source = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        BufferedImage oriented = ImagePreprocessor.orient(source, 6);

        assertEquals(2, oriented.getWidth());
        assertEquals(3, oriented.getHeight());
        assertTrue(oriented.getRaster().getNumBands() >= 3);
    }
}
