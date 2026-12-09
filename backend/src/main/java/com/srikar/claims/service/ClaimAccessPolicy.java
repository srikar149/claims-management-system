package com.srikar.claims.service;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.User;
import com.srikar.claims.exception.ForbiddenOperationException;

/**
 * Who may see a claim (and its history and documents):
 * admins see everything, adjusters see claims assigned to them, customers see their own.
 */
public final class ClaimAccessPolicy {

    private ClaimAccessPolicy() {
    }

    public static boolean canView(Claim claim, User actor) {
        return switch (actor.getRole()) {
            case ADMIN -> true;
            case ADJUSTER -> claim.isAssignedTo(actor);
            case CUSTOMER -> claim.isOwnedBy(actor);
        };
    }

    public static void requireCanView(Claim claim, User actor) {
        if (!canView(claim, actor)) {
            throw new ForbiddenOperationException("You do not have access to this claim");
        }
    }
}
