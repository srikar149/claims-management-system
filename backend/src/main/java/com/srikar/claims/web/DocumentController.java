package com.srikar.claims.web;

import com.srikar.claims.service.DocumentService;
import com.srikar.claims.web.dto.DocumentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/claims/{claimId}/documents")
@Tag(name = "Claim documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Attach a PDF, JPEG or PNG (max 10 MB) to a claim")
    public ResponseEntity<DocumentResponse> upload(@PathVariable Long claimId,
                                                   @RequestParam("file") MultipartFile file,
                                                   Principal principal) throws IOException {
        DocumentResponse saved = documentService.upload(claimId, file.getOriginalFilename(), file.getContentType(),
                file.getBytes(), principal.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping
    @Operation(summary = "List a claim's documents")
    public List<DocumentResponse> list(@PathVariable Long claimId, Principal principal) {
        return documentService.list(claimId, principal.getName());
    }

    @GetMapping("/{documentId}")
    @Operation(summary = "Download a document")
    public ResponseEntity<InputStreamResource> download(@PathVariable Long claimId, @PathVariable Long documentId,
                                                        Principal principal) {
        DocumentService.DocumentDownload d = documentService.download(claimId, documentId, principal.getName());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(d.contentType()))
                .contentLength(d.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(new InputStreamResource(d.content()));
    }
}
