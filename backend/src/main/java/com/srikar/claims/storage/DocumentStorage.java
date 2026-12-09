package com.srikar.claims.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * Where claim document bytes are kept. Two implementations:
 * {@link LocalDocumentStorage} (dev, tests, docker compose) and {@link S3DocumentStorage} (AWS).
 * Selected with {@code app.storage.type=local|s3}.
 */
public interface DocumentStorage {

    void store(String key, byte[] content, String contentType) throws IOException;

    InputStream open(String key) throws IOException;

    void delete(String key) throws IOException;
}
