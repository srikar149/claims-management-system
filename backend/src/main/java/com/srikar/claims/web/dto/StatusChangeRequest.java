package com.srikar.claims.web.dto;

import com.srikar.claims.domain.ClaimStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Move a claim to a new status.
 * <ul>
 *   <li>APPROVED requires {@code approvedAmount} (0 &lt; amount &lt;= amount claimed)</li>
 *   <li>REJECTED and INFO_REQUESTED require a {@code note} explaining why</li>
 * </ul>
 */
public record StatusChangeRequest(
        @NotNull ClaimStatus status,
        @Size(max = 1000) String note,
        @DecimalMin(value = "0.01") @Digits(integer = 10, fraction = 2) BigDecimal approvedAmount) {
}
