package com.srikar.claims.web.dto;

import com.srikar.claims.domain.ClaimStatus;
import com.srikar.claims.domain.ClaimStatusHistory;

import java.time.Instant;

public record HistoryResponse(ClaimStatus fromStatus, ClaimStatus toStatus, String changedBy, String note,
                              Instant changedAt) {

    public static HistoryResponse from(ClaimStatusHistory h) {
        return new HistoryResponse(h.getFromStatus(), h.getToStatus(), h.getChangedBy(), h.getNote(),
                h.getChangedAt());
    }
}
