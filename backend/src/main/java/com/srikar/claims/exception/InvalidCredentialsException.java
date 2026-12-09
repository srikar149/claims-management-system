package com.srikar.claims.exception;

public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        // Same message for unknown user and wrong password: don't reveal which usernames exist.
        super(ErrorCode.INVALID_CREDENTIALS, "Invalid username or password");
    }
}
