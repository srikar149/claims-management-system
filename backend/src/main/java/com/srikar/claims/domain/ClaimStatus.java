package com.srikar.claims.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Claim lifecycle. Allowed transitions:
 *
 * <pre>
 * SUBMITTED      -> UNDER_REVIEW
 * UNDER_REVIEW   -> APPROVED | REJECTED | INFO_REQUESTED
 * INFO_REQUESTED -> UNDER_REVIEW
 * APPROVED       -> PAID
 * REJECTED, PAID -> (terminal)
 * </pre>
 */
public enum ClaimStatus {
    SUBMITTED,
    UNDER_REVIEW,
    INFO_REQUESTED,
    APPROVED,
    REJECTED,
    PAID;

    public Set<ClaimStatus> allowedNext() {
        return switch (this) {
            case SUBMITTED -> EnumSet.of(UNDER_REVIEW);
            case UNDER_REVIEW -> EnumSet.of(APPROVED, REJECTED, INFO_REQUESTED);
            case INFO_REQUESTED -> EnumSet.of(UNDER_REVIEW);
            case APPROVED -> EnumSet.of(PAID);
            case REJECTED, PAID -> EnumSet.noneOf(ClaimStatus.class);
        };
    }

    public boolean canTransitionTo(ClaimStatus target) {
        return target != null && allowedNext().contains(target);
    }

    public boolean isTerminal() {
        return allowedNext().isEmpty();
    }

    /** Customers may edit a claim only before review starts or when more information was requested. */
    public boolean isEditableByCustomer() {
        return this == SUBMITTED || this == INFO_REQUESTED;
    }
}
