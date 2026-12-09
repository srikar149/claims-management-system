package com.srikar.claims.repository;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClaimDocumentRepository extends JpaRepository<ClaimDocument, Long> {

    List<ClaimDocument> findByClaimOrderByUploadedAtAscIdAsc(Claim claim);

    Optional<ClaimDocument> findByIdAndClaim(Long id, Claim claim);

    long countByClaim(Claim claim);
}
