package com.srikar.claims.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/** Metadata for a file attached to a claim. The bytes live in DocumentStorage (local disk or S3). */
@Entity
@Table(name = "claim_documents")
public class ClaimDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claim_id")
    private Claim claim;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false, length = 100)
    private String contentType;

    @Column(nullable = false)
    private long sizeBytes;

    /** SHA-256 of the content, for integrity checks and duplicate detection. */
    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(nullable = false, unique = true, length = 300)
    private String storageKey;

    @Column(nullable = false, length = 50)
    private String uploadedBy;

    @Column(nullable = false)
    private Instant uploadedAt = Instant.now();

    protected ClaimDocument() {
        // for JPA
    }

    public ClaimDocument(Claim claim, String fileName, String contentType, long sizeBytes, String sha256,
                         String storageKey, String uploadedBy) {
        this.claim = claim;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.storageKey = storageKey;
        this.uploadedBy = uploadedBy;
    }

    public Long getId() { return id; }
    public Claim getClaim() { return claim; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getSha256() { return sha256; }
    public String getStorageKey() { return storageKey; }
    public String getUploadedBy() { return uploadedBy; }
    public Instant getUploadedAt() { return uploadedAt; }

    public void setId(Long id) { this.id = id; }
}
