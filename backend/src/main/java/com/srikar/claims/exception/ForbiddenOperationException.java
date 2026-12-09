package com.srikar.claims.exception;

/** Thrown when an authenticated user tries to touch a record they do not own or are not assigned to. */
public class ForbiddenOperationException extends ApiException {

    public ForbiddenOperationException(String message) {
        super(ErrorCode.ACCESS_DENIED, message);
    }
}
