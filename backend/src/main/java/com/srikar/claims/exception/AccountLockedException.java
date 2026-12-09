package com.srikar.claims.exception;

public class AccountLockedException extends ApiException {

    public AccountLockedException() {
        super(ErrorCode.ACCOUNT_LOCKED, "Too many failed attempts. Try again later.");
    }
}
