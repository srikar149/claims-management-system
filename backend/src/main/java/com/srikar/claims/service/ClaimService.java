package com.srikar.claims.service;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimStatus;
import com.srikar.claims.domain.ClaimStatusHistory;
import com.srikar.claims.domain.Role;
import com.srikar.claims.domain.User;
import com.srikar.claims.exception.BusinessRuleException;
import com.srikar.claims.exception.ForbiddenOperationException;
import com.srikar.claims.exception.InvalidStatusTransitionException;
import com.srikar.claims.exception.ResourceNotFoundException;
import com.srikar.claims.repository.ClaimRepository;
import com.srikar.claims.repository.ClaimStatusHistoryRepository;
import com.srikar.claims.repository.UserRepository;
import com.srikar.claims.web.dto.ClaimResponse;
import com.srikar.claims.web.dto.CreateClaimRequest;
import com.srikar.claims.web.dto.HistoryResponse;
import com.srikar.claims.web.dto.PageResponse;
import com.srikar.claims.web.dto.StatusChangeRequest;
import com.srikar.claims.web.dto.UpdateClaimRequest;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Business logic for the claim lifecycle. All ownership / assignment checks live here so that
 * they are enforced the same way no matter which controller calls in.
 */
@Service
public class ClaimService {

    private static final Logger log = LoggerFactory.getLogger(ClaimService.class);

    private final ClaimRepository claimRepository;
    private final ClaimStatusHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final ClaimNumberGenerator claimNumberGenerator;
    private final MeterRegistry meterRegistry;

    public ClaimService(ClaimRepository claimRepository,
                        ClaimStatusHistoryRepository historyRepository,
                        UserRepository userRepository,
                        ClaimNumberGenerator claimNumberGenerator,
                        MeterRegistry meterRegistry) {
        this.claimRepository = claimRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.claimNumberGenerator = claimNumberGenerator;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public ClaimResponse submit(CreateClaimRequest req, String username) {
        User customer = loadUser(username);
        if (customer.getRole() != Role.CUSTOMER) {
            throw new ForbiddenOperationException("Only customers can submit claims");
        }
        Claim claim = new Claim(claimNumberGenerator.next(), req.policyNumber(), req.type(),
                req.description().trim(), req.amountClaimed(), req.incidentDate(), customer);
        Claim saved = claimRepository.save(claim);
        historyRepository.save(new ClaimStatusHistory(saved, null, ClaimStatus.SUBMITTED, username,
                "Claim submitted"));
        log.info("event=CLAIM_SUBMITTED claimNumber={} user={} type={} amount={}",
                saved.getClaimNumber(), username, saved.getType(), saved.getAmountClaimed());
        // Business metrics, exposed at /actuator/prometheus as claims_submitted_total{type=...}
        meterRegistry.counter("claims.submitted", "type", saved.getType().name()).increment();
        meterRegistry.summary("claims.amount.claimed", "type", saved.getType().name())
                .record(saved.getAmountClaimed().doubleValue());
        return ClaimResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ClaimResponse get(Long id, String username) {
        User actor = loadUser(username);
        Claim claim = loadClaim(id);
        requireCanView(claim, actor);
        return ClaimResponse.from(claim);
    }

    /**
     * Customers see their own claims, adjusters see claims assigned to them, admins see everything.
     */
    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> list(String username, ClaimStatus status, Pageable pageable) {
        User actor = loadUser(username);
        Page<Claim> page = switch (actor.getRole()) {
            case CUSTOMER -> status == null
                    ? claimRepository.findByCustomer(actor, pageable)
                    : claimRepository.findByCustomerAndStatus(actor, status, pageable);
            case ADJUSTER -> status == null
                    ? claimRepository.findByAssignedAdjuster(actor, pageable)
                    : claimRepository.findByAssignedAdjusterAndStatus(actor, status, pageable);
            case ADMIN -> status == null
                    ? claimRepository.findAll(pageable)
                    : claimRepository.findByStatus(status, pageable);
        };
        return PageResponse.from(page, ClaimResponse::from);
    }

    @Transactional
    public ClaimResponse update(Long id, UpdateClaimRequest req, String username) {
        User actor = loadUser(username);
        Claim claim = loadClaim(id);
        if (!claim.isOwnedBy(actor)) {
            throw new ForbiddenOperationException("Only the customer who filed the claim can edit it");
        }
        ClaimStatus current = claim.getStatus();
        if (!current.isEditableByCustomer()) {
            throw new BusinessRuleException("Claim can no longer be edited (status " + current + ")");
        }
        claim.setDescription(req.description().trim());
        claim.setAmountClaimed(req.amountClaimed());

        // Responding to an information request automatically sends the claim back for review.
        if (current == ClaimStatus.INFO_REQUESTED) {
            recordTransition(claim, ClaimStatus.UNDER_REVIEW, username, "Customer provided additional information");
        }
        log.info("event=CLAIM_UPDATED claimNumber={} user={}", claim.getClaimNumber(), username);
        return ClaimResponse.from(claim);
    }

    @Transactional
    public ClaimResponse assign(Long id, Long adjusterId, String username) {
        Claim claim = loadClaim(id);
        if (claim.getStatus().isTerminal()) {
            throw new BusinessRuleException("Cannot assign a claim that is already " + claim.getStatus());
        }
        User adjuster = userRepository.findById(adjusterId)
                .orElseThrow(() -> ResourceNotFoundException.user(adjusterId));
        if (adjuster.getRole() != Role.ADJUSTER || !adjuster.isActive()) {
            throw new BusinessRuleException("User " + adjuster.getUsername() + " is not an active adjuster");
        }
        claim.setAssignedAdjuster(adjuster);
        log.info("event=CLAIM_ASSIGNED claimNumber={} adjuster={} by={}",
                claim.getClaimNumber(), adjuster.getUsername(), username);
        return ClaimResponse.from(claim);
    }

    @Transactional
    public ClaimResponse changeStatus(Long id, StatusChangeRequest req, String username) {
        User actor = loadUser(username);
        Claim claim = loadClaim(id);

        if (actor.getRole() == Role.CUSTOMER) {
            throw new ForbiddenOperationException("Customers cannot change claim status");
        }
        if (actor.getRole() == Role.ADJUSTER && !claim.isAssignedTo(actor)) {
            throw new ForbiddenOperationException("Claim is not assigned to you");
        }

        ClaimStatus target = req.status();
        if (!claim.getStatus().canTransitionTo(target)) {
            throw new InvalidStatusTransitionException(claim.getStatus(), target);
        }
        validateTransitionRules(claim, req, actor);

        if (target == ClaimStatus.APPROVED) {
            claim.setAmountApproved(req.approvedAmount());
        }
        if (req.note() != null && !req.note().isBlank()) {
            claim.setDecisionNotes(req.note().trim());
        }
        recordTransition(claim, target, username, req.note());
        return ClaimResponse.from(claim);
    }

    @Transactional(readOnly = true)
    public List<HistoryResponse> history(Long id, String username) {
        User actor = loadUser(username);
        Claim claim = loadClaim(id);
        requireCanView(claim, actor);
        return historyRepository.findByClaimOrderByChangedAtAscIdAsc(claim).stream()
                .map(HistoryResponse::from)
                .toList();
    }

    // ---------------------------------------------------------------- helpers

    private void validateTransitionRules(Claim claim, StatusChangeRequest req, User actor) {
        switch (req.status()) {
            case UNDER_REVIEW -> {
                if (claim.getAssignedAdjuster() == null) {
                    throw new BusinessRuleException("Assign an adjuster before starting review");
                }
            }
            case APPROVED -> {
                BigDecimal approved = req.approvedAmount();
                if (approved == null) {
                    throw new BusinessRuleException("approvedAmount is required to approve a claim");
                }
                if (approved.compareTo(claim.getAmountClaimed()) > 0) {
                    throw new BusinessRuleException("approvedAmount cannot exceed the amount claimed ("
                            + claim.getAmountClaimed() + ")");
                }
            }
            case REJECTED, INFO_REQUESTED -> {
                if (req.note() == null || req.note().isBlank()) {
                    throw new BusinessRuleException("A note is required when the status is " + req.status());
                }
            }
            case PAID -> {
                if (actor.getRole() != Role.ADMIN) {
                    throw new ForbiddenOperationException("Only an admin can mark a claim as PAID");
                }
            }
            default -> {
                // no extra rules
            }
        }
    }

    private void recordTransition(Claim claim, ClaimStatus target, String username, String note) {
        ClaimStatus from = claim.getStatus();
        claim.setStatus(target);
        historyRepository.save(new ClaimStatusHistory(claim, from, target, username, note));
        meterRegistry.counter("claims.status.transitions", "from", String.valueOf(from), "to", target.name())
                .increment();
        log.info("event=CLAIM_STATUS_CHANGED claimNumber={} from={} to={} by={}",
                claim.getClaimNumber(), from, target, username);
    }

    private void requireCanView(Claim claim, User actor) {
        ClaimAccessPolicy.requireCanView(claim, actor);
    }

    private Claim loadClaim(Long id) {
        return claimRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.claim(id));
    }

    private User loadUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> ResourceNotFoundException.user(username));
    }
}
