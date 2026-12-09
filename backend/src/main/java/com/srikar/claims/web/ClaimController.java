package com.srikar.claims.web;

import com.srikar.claims.domain.ClaimStatus;
import com.srikar.claims.service.ClaimService;
import com.srikar.claims.web.dto.AssignClaimRequest;
import com.srikar.claims.web.dto.ClaimResponse;
import com.srikar.claims.web.dto.CreateClaimRequest;
import com.srikar.claims.web.dto.HistoryResponse;
import com.srikar.claims.web.dto.PageResponse;
import com.srikar.claims.web.dto.StatusChangeRequest;
import com.srikar.claims.web.dto.UpdateClaimRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/claims")
@Tag(name = "Claims")
public class ClaimController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ClaimService claimService;

    public ClaimController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Submit a new claim (customer)")
    public ResponseEntity<ClaimResponse> submit(@Valid @RequestBody CreateClaimRequest request, Principal principal) {
        ClaimResponse created = claimService.submit(request, principal.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List claims visible to the current user, optionally filtered by status")
    public PageResponse<ClaimResponse> list(@RequestParam(required = false) ClaimStatus status,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size,
                                            Principal principal) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return claimService.list(principal.getName(), status, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one claim")
    public ClaimResponse get(@PathVariable Long id, Principal principal) {
        return claimService.get(id, principal.getName());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Edit a claim (owner only, while SUBMITTED or INFO_REQUESTED)")
    public ClaimResponse update(@PathVariable Long id, @Valid @RequestBody UpdateClaimRequest request,
                                Principal principal) {
        return claimService.update(id, request, principal.getName());
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Assign an adjuster to a claim (admin)")
    public ClaimResponse assign(@PathVariable Long id, @Valid @RequestBody AssignClaimRequest request,
                                Principal principal) {
        return claimService.assign(id, request.adjusterId(), principal.getName());
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADJUSTER','ADMIN')")
    @Operation(summary = "Move a claim through its workflow (adjuster/admin)")
    public ClaimResponse changeStatus(@PathVariable Long id, @Valid @RequestBody StatusChangeRequest request,
                                      Principal principal) {
        return claimService.changeStatus(id, request, principal.getName());
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Audit trail of status changes")
    public List<HistoryResponse> history(@PathVariable Long id, Principal principal) {
        return claimService.history(id, principal.getName());
    }
}
