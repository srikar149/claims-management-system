package com.srikar.claims.repository;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClaimStatusHistoryRepository extends JpaRepository<ClaimStatusHistory, Long> {

    List<ClaimStatusHistory> findByClaimOrderByChangedAtAscIdAsc(Claim claim);
}
