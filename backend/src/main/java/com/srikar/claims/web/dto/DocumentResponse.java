package com.srikar.claims.web.dto;

import com.srikar.claims.domain.ClaimDocument;

import java.time.Instant;

public record DocumentResponse(Long id, String fileName, String contentType, long sizeBytes, String sha256,
                               String uploadedBy, Instant uploadedAt) {

    public static DocumentResponse from(ClaimDocument d) {
        return new DocumentResponse(d.getId(), d.getFileName(), d.getContentType(), d.getSizeBytes(),
                d.getSha256(), d.getUploadedBy(), d.getUploadedAt());
    }
}
