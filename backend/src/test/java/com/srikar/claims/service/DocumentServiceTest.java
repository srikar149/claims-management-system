package com.srikar.claims.service;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimDocument;
import com.srikar.claims.domain.ClaimStatus;
import com.srikar.claims.domain.ClaimType;
import com.srikar.claims.domain.Role;
import com.srikar.claims.domain.User;
import com.srikar.claims.exception.ApiException;
import com.srikar.claims.exception.BusinessRuleException;
import com.srikar.claims.exception.ErrorCode;
import com.srikar.claims.exception.ForbiddenOperationException;
import com.srikar.claims.exception.StorageException;
import com.srikar.claims.repository.ClaimDocumentRepository;
import com.srikar.claims.repository.ClaimRepository;
import com.srikar.claims.repository.UserRepository;
import com.srikar.claims.storage.DocumentStorage;
import com.srikar.claims.web.dto.DocumentResponse;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    static final byte[] PDF = "%PDF-1.7 test".getBytes();
    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

    @Mock private ClaimRepository claimRepository;
    @Mock private ClaimDocumentRepository documentRepository;
    @Mock private UserRepository userRepository;
    @Mock private DocumentStorage storage;

    private DocumentService service;
    private User customer;
    private User stranger;
    private Claim claim;

    @BeforeEach
    void setUp() {
        service = new DocumentService(claimRepository, documentRepository, userRepository, storage,
                new SimpleMeterRegistry(), 2);
        customer = new User("sam", "h", "Sam", "s@example.com", Role.CUSTOMER);
        customer.setId(1L);
        stranger = new User("kim", "h", "Kim", "k@example.com", Role.CUSTOMER);
        stranger.setId(2L);
        claim = new Claim("CLM-20261128-ABCDEF", "POL-123456", ClaimType.AUTO, "Rear-ended at a light",
                new BigDecimal("2500.00"), LocalDate.now(), customer);
        claim.setId(10L);
    }

    private void given(User user) {
        when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
        when(claimRepository.findById(10L)).thenReturn(Optional.of(claim));
    }

    @Test
    void uploadStoresFileThenSavesMetadata() throws IOException {
        given(customer);
        when(documentRepository.save(any(ClaimDocument.class))).thenAnswer(inv -> {
            ClaimDocument d = inv.getArgument(0);
            d.setId(5L);
            return d;
        });

        DocumentResponse r = service.upload(10L, "C:\\Users\\sam\\repair estimate.pdf", "application/pdf", PDF, "sam");

        assertThat(r.id()).isEqualTo(5L);
        assertThat(r.fileName()).isEqualTo("repair_estimate.pdf");
        assertThat(r.sizeBytes()).isEqualTo(PDF.length);
        assertThat(r.sha256()).hasSize(64);
        verify(storage).store(org.mockito.ArgumentMatchers.startsWith("claims/10/"), eq(PDF), eq("application/pdf"));
    }

    @Test
    void failedDatabaseInsertRemovesTheStoredFile() throws IOException {
        given(customer);
        when(documentRepository.save(any(ClaimDocument.class))).thenThrow(new IllegalStateException("db down"));
        assertThatThrownBy(() -> service.upload(10L, "a.pdf", "application/pdf", PDF, "sam"))
                .isInstanceOf(IllegalStateException.class);
        verify(storage).delete(org.mockito.ArgumentMatchers.startsWith("claims/10/"));
    }

    @Test
    void storageFailureIsReportedAs503() throws IOException {
        given(customer);
        doThrow(new IOException("disk full")).when(storage).store(anyString(), any(), anyString());
        assertThatThrownBy(() -> service.upload(10L, "a.pdf", "application/pdf", PDF, "sam"))
                .isInstanceOf(StorageException.class);
        verify(documentRepository, never()).save(any());
    }

    @Test
    void strangerCannotUpload() {
        given(stranger);
        assertThatThrownBy(() -> service.upload(10L, "a.pdf", "application/pdf", PDF, "kim"))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void closedClaimRejectsDocuments() {
        claim.setStatus(ClaimStatus.PAID);
        given(customer);
        assertThatThrownBy(() -> service.upload(10L, "a.pdf", "application/pdf", PDF, "sam"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void perClaimLimitIsEnforced() {
        given(customer);
        when(documentRepository.countByClaim(claim)).thenReturn(2L);
        assertThatThrownBy(() -> service.upload(10L, "a.pdf", "application/pdf", PDF, "sam"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("at most 2");
    }

    @Test
    void acceptsMatchingSignatures() {
        DocumentService.validate("application/pdf", PDF);
        DocumentService.validate("image/png", PNG);
        DocumentService.validate("IMAGE/JPEG", JPEG);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "executable renamed to pdf, application/pdf, MZ-executable",
            "html, text/html, <html>",
            "png declared as jpeg, image/jpeg, PNGDATA"
    })
    void rejectsDisallowedOrMismatchedFiles(String name, String contentType, String body) {
        assertThatThrownBy(() -> DocumentService.validate(contentType, body.getBytes()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_DOCUMENT);
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertThatThrownBy(() -> DocumentService.validate("application/pdf", new byte[0]))
                .isInstanceOf(ApiException.class);
        byte[] big = new byte[(int) DocumentService.MAX_BYTES + 1];
        System.arraycopy(PDF, 0, big, 0, PDF.length);
        assertThatThrownBy(() -> DocumentService.validate("application/pdf", big))
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);
    }

    @Test
    void sanitizesFileNames() {
        assertThat(DocumentService.sanitizeFileName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(DocumentService.sanitizeFileName("..hidden.pdf")).isEqualTo("hidden.pdf");
        assertThat(DocumentService.sanitizeFileName("photo (1).jpg")).isEqualTo("photo__1_.jpg");
        assertThat(DocumentService.sanitizeFileName(null)).isEqualTo("document");
        assertThat(DocumentService.sanitizeFileName("a".repeat(150) + ".pdf")).hasSize(100).endsWith(".pdf");
    }
}
