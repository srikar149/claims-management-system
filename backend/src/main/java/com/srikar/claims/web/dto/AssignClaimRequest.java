package com.srikar.claims.web.dto;

import jakarta.validation.constraints.NotNull;

public record AssignClaimRequest(@NotNull Long adjusterId) {
}
