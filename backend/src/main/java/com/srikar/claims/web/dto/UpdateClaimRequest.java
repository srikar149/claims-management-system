package com.srikar.claims.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Customer edit: allowed while the claim is SUBMITTED or INFO_REQUESTED. */
public record UpdateClaimRequest(
        @NotBlank @Size(min = 10, max = 2000)
        String description,

        @NotNull
        @DecimalMin(value = "0.01", message = "must be greater than 0")
        @DecimalMax(value = "1000000.00", message = "must not exceed 1,000,000.00")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amountClaimed) {
}
