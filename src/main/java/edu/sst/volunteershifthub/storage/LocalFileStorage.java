package edu.sst.volunteershifthub.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.UUID;

import edu.sst.volunteershifthub.config.AppProperties;
import org.springframework.stereotype.Component;

@Component
class LocalFileStorage implements FileStorage {
    private final Path root;

    LocalFileStorage(AppProperties properties) throws IOException {
        root = Files.createDirectories(properties.uploadRoot().toAbsolutePath().normalize()).toRealPath();
    }

    @Override
    public String write(byte[] content) throws IOException {
        String key = UUID.randomUUID().toString();
        Path target = resolve(key);
        try {
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return key;
        } catch (FileAlreadyExistsException error) {
            throw error;
        } catch (IOException error) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException cleanup) {
                error.addSuppressed(cleanup);
            }
            throw error;
        }
    }

    @Override
    public byte[] read(String key, long expectedSize) throws IOException {
        try (InputStream stream = Files.newInputStream(resolve(key), LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = stream.readNBytes(Math.toIntExact(expectedSize + 1));
            if (bytes.length != expectedSize) {
                throw new IOException("Avatar file length disagrees with its metadata.");
            }
            return bytes;
        }
    }

    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(resolve(key));
    }

    private Path resolve(String key) {
        if (!UUID.fromString(key).toString().equals(key)) {
            throw new IllegalArgumentException("Invalid storage identifier.");
        }
        return root.resolve(key);
    }
}
