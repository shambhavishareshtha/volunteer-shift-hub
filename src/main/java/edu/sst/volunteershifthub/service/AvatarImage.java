package edu.sst.volunteershifthub.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import edu.sst.volunteershifthub.error.ApiException;
import org.springframework.web.multipart.MultipartFile;

record AvatarImage(String contentType, byte[] bytes) {
    private static final int MAX_DIMENSION = 2048;

    static AvatarImage validate(MultipartFile file, long limit) {
        if (file.isEmpty() || file.getSize() > limit) {
            throw ApiException.badInput("Select a nonempty image within the configured avatar size limit.");
        }
        try (InputStream input = file.getInputStream();
             MemoryCacheImageInputStream imageInput = new MemoryCacheImageInputStream(input)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw invalidImage();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("jpeg") && !format.equals("png")) {
                    throw invalidImage();
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
                    throw ApiException.badInput("Avatar width and height must each be at most 2048 pixels.");
                }
                BufferedImage decoded = reader.read(0);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
                    if (!ImageIO.write(decoded, format, output)) {
                        throw invalidImage();
                    }
                }
                if (bytes.size() > limit) {
                    throw ApiException.badInput("The decoded image exceeds the configured avatar size limit.");
                }
                return new AvatarImage("image/" + format, bytes.toByteArray());
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException error) {
            throw invalidImage();
        }
    }

    private static ApiException invalidImage() {
        return ApiException.badInput("The avatar must be a readable JPEG or PNG.");
    }
}
