package com.srikar.claims.exception;

public class DuplicateUsernameException extends ApiException {

    public DuplicateUsernameException(String username) {
        super(ErrorCode.USERNAME_TAKEN, "Username '" + username + "' is already taken");
    }
}
