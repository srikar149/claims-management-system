package com.srikar.claims.web.dto;

import com.srikar.claims.domain.ClaimType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateClaimRequest(
        @NotBlank
        @Pattern(regexp = "^POL-\\d{6}$", message = "must look like POL-123456")
        String policyNumber,

        @NotNull
        ClaimType type,

        @NotBlank @Size(min = 10, max = 2000)
        String description,

        @NotNull
        @DecimalMin(value = "0.01", message = "must be greater than 0")
        @DecimalMax(value = "1000000.00", message = "must not exceed 1,000,000.00")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amountClaimed,

        @NotNull @PastOrPresent
        LocalDate incidentDate) {
}
