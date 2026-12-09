package com.srikar.claims.exception;

public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(ErrorCode code, String message) {
        super(code, message);
    }

    public static ResourceNotFoundException claim(Long id) {
        return new ResourceNotFoundException(ErrorCode.CLAIM_NOT_FOUND, "Claim " + id + " was not found");
    }

    public static ResourceNotFoundException user(Object idOrName) {
        return new ResourceNotFoundException(ErrorCode.USER_NOT_FOUND, "User " + idOrName + " was not found");
    }
}
