package edu.sst.volunteershifthub.storage;

import java.io.IOException;

public interface FileStorage {
    String write(byte[] content) throws IOException;
    byte[] read(String key, long expectedSize) throws IOException;
    void delete(String key) throws IOException;
}
