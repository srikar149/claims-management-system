package com.srikar.claims.web.dto;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimStatus;
import com.srikar.claims.domain.ClaimType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ClaimResponse(
        Long id,
        String claimNumber,
        String policyNumber,
        ClaimType type,
        String description,
        BigDecimal amountClaimed,
        BigDecimal amountApproved,
        LocalDate incidentDate,
        ClaimStatus status,
        String customerUsername,
        String assignedAdjusterUsername,
        String decisionNotes,
        Instant createdAt,
        Instant updatedAt) {

    public static ClaimResponse from(Claim c) {
        return new ClaimResponse(
                c.getId(),
                c.getClaimNumber(),
                c.getPolicyNumber(),
                c.getType(),
                c.getDescription(),
                c.getAmountClaimed(),
                c.getAmountApproved(),
                c.getIncidentDate(),
                c.getStatus(),
                c.getCustomer() != null ? c.getCustomer().getUsername() : null,
                c.getAssignedAdjuster() != null ? c.getAssignedAdjuster().getUsername() : null,
                c.getDecisionNotes(),
                c.getCreatedAt(),
                c.getUpdatedAt());
    }
}
