package com.srikar.claims.exception;

/** Document storage (local disk or S3) failed. Mapped to 503 and logged as an ERROR for monitoring. */
public class StorageException extends ApiException {

    public StorageException(String message, Throwable cause) {
        super(ErrorCode.STORAGE_UNAVAILABLE, message);
        initCause(cause);
    }
}
