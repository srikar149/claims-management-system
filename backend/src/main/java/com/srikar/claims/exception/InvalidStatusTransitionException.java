package com.srikar.claims.exception;

import com.srikar.claims.domain.ClaimStatus;

public class InvalidStatusTransitionException extends ApiException {

    public InvalidStatusTransitionException(ClaimStatus from, ClaimStatus to) {
        super(ErrorCode.INVALID_STATUS_TRANSITION,
                "Cannot move claim from " + from + " to " + to + ". Allowed: " + from.allowedNext());
    }
}
