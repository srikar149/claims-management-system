package com.srikar.claims.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "claims")
public class Claim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String claimNumber;

    @Column(nullable = false, length = 20)
    private String policyNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "claim_type", nullable = false, length = 20)
    private ClaimType type;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amountClaimed;

    @Column(precision = 12, scale = 2)
    private BigDecimal amountApproved;

    @Column(nullable = false)
    private LocalDate incidentDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClaimStatus status = ClaimStatus.SUBMITTED;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "adjuster_id")
    private User assignedAdjuster;

    @Column(length = 1000)
    private String decisionNotes;

    /** Optimistic locking: two adjusters saving the same claim at once -> the second gets HTTP 409. */
    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected Claim() {
        // for JPA
    }

    public Claim(String claimNumber, String policyNumber, ClaimType type, String description,
                 BigDecimal amountClaimed, LocalDate incidentDate, User customer) {
        this.claimNumber = claimNumber;
        this.policyNumber = policyNumber;
        this.type = type;
        this.description = description;
        this.amountClaimed = amountClaimed;
        this.incidentDate = incidentDate;
        this.customer = customer;
    }

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }

    public boolean isOwnedBy(User user) {
        return customer != null && user != null && customer.getId() != null
                && customer.getId().equals(user.getId());
    }

    public boolean isAssignedTo(User user) {
        return assignedAdjuster != null && user != null && assignedAdjuster.getId() != null
                && assignedAdjuster.getId().equals(user.getId());
    }

    public Long getId() { return id; }
    public String getClaimNumber() { return claimNumber; }
    public String getPolicyNumber() { return policyNumber; }
    public ClaimType getType() { return type; }
    public String getDescription() { return description; }
    public BigDecimal getAmountClaimed() { return amountClaimed; }
    public BigDecimal getAmountApproved() { return amountApproved; }
    public LocalDate getIncidentDate() { return incidentDate; }
    public ClaimStatus getStatus() { return status; }
    public User getCustomer() { return customer; }
    public User getAssignedAdjuster() { return assignedAdjuster; }
    public String getDecisionNotes() { return decisionNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }

    public void setId(Long id) { this.id = id; }
    public void setDescription(String description) { this.description = description; }
    public void setAmountClaimed(BigDecimal amountClaimed) { this.amountClaimed = amountClaimed; }
    public void setAmountApproved(BigDecimal amountApproved) { this.amountApproved = amountApproved; }
    public void setStatus(ClaimStatus status) { this.status = status; }
    public void setAssignedAdjuster(User assignedAdjuster) { this.assignedAdjuster = assignedAdjuster; }
    public void setDecisionNotes(String decisionNotes) { this.decisionNotes = decisionNotes; }
}
