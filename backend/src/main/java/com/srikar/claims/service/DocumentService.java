package com.srikar.claims.service;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimDocument;
import com.srikar.claims.domain.User;
import com.srikar.claims.exception.ApiException;
import com.srikar.claims.exception.BusinessRuleException;
import com.srikar.claims.exception.ErrorCode;
import com.srikar.claims.exception.ResourceNotFoundException;
import com.srikar.claims.exception.StorageException;
import com.srikar.claims.repository.ClaimDocumentRepository;
import com.srikar.claims.repository.ClaimRepository;
import com.srikar.claims.repository.UserRepository;
import com.srikar.claims.storage.DocumentStorage;
import com.srikar.claims.web.dto.DocumentResponse;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Upload, list and download supporting documents (photos, estimates, police reports) for a claim.
 *
 * <p>Security checks on upload: allowed types only (PDF, JPEG, PNG), the file's first bytes must match the
 * declared type (so an executable renamed to .pdf is rejected), filenames are sanitized, and storage keys
 * are generated server-side.
 */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);
    static final long MAX_BYTES = 10L * 1024 * 1024;

    /** Allowed content types and the "magic bytes" each file must start with. */
    private static final Map<String, byte[]> SIGNATURES = Map.of(
            "application/pdf", new byte[]{0x25, 0x50, 0x44, 0x46},                 // %PDF
            "image/png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A},
            "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});

    private final ClaimRepository claimRepository;
    private final ClaimDocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final DocumentStorage storage;
    private final MeterRegistry meterRegistry;
    private final int maxPerClaim;

    public DocumentService(ClaimRepository claimRepository, ClaimDocumentRepository documentRepository,
                           UserRepository userRepository, DocumentStorage storage, MeterRegistry meterRegistry,
                           @Value("${app.documents.max-per-claim:20}") int maxPerClaim) {
        this.claimRepository = claimRepository;
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.storage = storage;
        this.meterRegistry = meterRegistry;
        this.maxPerClaim = maxPerClaim;
    }

    @Transactional
    public DocumentResponse upload(Long claimId, String originalName, String contentType, byte[] content,
                                   String username) {
        User actor = loadUser(username);
        Claim claim = loadClaim(claimId);
        ClaimAccessPolicy.requireCanView(claim, actor);
        if (claim.getStatus().isTerminal()) {
            throw new BusinessRuleException("Documents cannot be added to a " + claim.getStatus() + " claim");
        }
        if (documentRepository.countByClaim(claim) >= maxPerClaim) {
            throw new BusinessRuleException("A claim can have at most " + maxPerClaim + " documents");
        }
        validate(contentType, content);

        String key = "claims/" + claim.getId() + "/" + UUID.randomUUID();
        try {
            storage.store(key, content, contentType);
        } catch (IOException e) {
            throw new StorageException("Document storage is unavailable", e);
        }
        try {
            ClaimDocument saved = documentRepository.save(new ClaimDocument(claim, sanitizeFileName(originalName),
                    contentType, content.length, sha256(content), key, username));
            meterRegistry.counter("claims.documents.uploaded", "contentType", contentType).increment();
            log.info("event=DOCUMENT_UPLOADED claimNumber={} documentId={} sizeBytes={} user={}",
                    claim.getClaimNumber(), saved.getId(), content.length, username);
            return DocumentResponse.from(saved);
        } catch (RuntimeException e) {
            deleteQuietly(key); // compensate: don't leave an orphan file if the DB insert fails
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> list(Long claimId, String username) {
        Claim claim = loadClaim(claimId);
        ClaimAccessPolicy.requireCanView(claim, loadUser(username));
        return documentRepository.findByClaimOrderByUploadedAtAscIdAsc(claim).stream()
                .map(DocumentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public DocumentDownload download(Long claimId, Long documentId, String username) {
        Claim claim = loadClaim(claimId);
        ClaimAccessPolicy.requireCanView(claim, loadUser(username));
        ClaimDocument doc = documentRepository.findByIdAndClaim(documentId, claim)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.DOCUMENT_NOT_FOUND,
                        "Document " + documentId + " was not found on claim " + claimId));
        try {
            return new DocumentDownload(doc.getFileName(), doc.getContentType(), doc.getSizeBytes(),
                    storage.open(doc.getStorageKey()));
        } catch (IOException e) {
            throw new StorageException("Document storage is unavailable", e);
        }
    }

    // ---------------------------------------------------------------- helpers

    static void validate(String contentType, byte[] content) {
        if (content == null || content.length == 0) {
            throw invalid("File is empty");
        }
        if (content.length > MAX_BYTES) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "File is too large (max 10 MB)");
        }
        byte[] signature = contentType == null ? null : SIGNATURES.get(contentType.toLowerCase());
        if (signature == null) {
            throw invalid("Only PDF, JPEG and PNG files are allowed");
        }
        if (content.length < signature.length) {
            throw invalid("File content does not match its type " + contentType);
        }
        for (int i = 0; i < signature.length; i++) {
            if (content[i] != signature[i]) {
                throw invalid("File content does not match its type " + contentType);
            }
        }
    }

    /** Keep only the last path segment and a safe character set; never trust client file names. */
    static String sanitizeFileName(String name) {
        String base = name == null ? "" : name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("^\\.+", "");
        if (base.isBlank()) {
            base = "document";
        }
        return base.length() > 100 ? base.substring(base.length() - 100) : base;
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.INVALID_DOCUMENT, message);
    }

    private void deleteQuietly(String key) {
        try {
            storage.delete(key);
        } catch (IOException e) {
            log.warn("event=ORPHAN_DOCUMENT key={} message=\"{}\"", key, e.getMessage());
        }
    }

    private Claim loadClaim(Long id) {
        return claimRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.claim(id));
    }

    private User loadUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> ResourceNotFoundException.user(username));
    }

    public record DocumentDownload(String fileName, String contentType, long sizeBytes, InputStream content) {
    }
}
