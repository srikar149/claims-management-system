package com.srikar.claims.repository;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimStatus;
import com.srikar.claims.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    Page<Claim> findByCustomer(User customer, Pageable pageable);

    Page<Claim> findByCustomerAndStatus(User customer, ClaimStatus status, Pageable pageable);

    Page<Claim> findByAssignedAdjuster(User adjuster, Pageable pageable);

    Page<Claim> findByAssignedAdjusterAndStatus(User adjuster, ClaimStatus status, Pageable pageable);

    Page<Claim> findByStatus(ClaimStatus status, Pageable pageable);

    boolean existsByClaimNumber(String claimNumber);
}
