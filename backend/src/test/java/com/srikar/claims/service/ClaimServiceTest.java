package com.srikar.claims.service;

import com.srikar.claims.domain.Claim;
import com.srikar.claims.domain.ClaimStatus;
import com.srikar.claims.domain.ClaimStatusHistory;
import com.srikar.claims.domain.ClaimType;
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
import com.srikar.claims.web.dto.PageResponse;
import com.srikar.claims.web.dto.StatusChangeRequest;
import com.srikar.claims.web.dto.UpdateClaimRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClaimServiceTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private ClaimStatusHistoryRepository historyRepository;
    @Mock private UserRepository userRepository;
    @Mock private ClaimNumberGenerator claimNumberGenerator;

    private SimpleMeterRegistry meterRegistry;
    private ClaimService claimService;

    private User customer;
    private User otherCustomer;
    private User adjuster;
    private User otherAdjuster;
    private User admin;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        claimService = new ClaimService(claimRepository, historyRepository, userRepository, claimNumberGenerator,
                meterRegistry);
        customer = user(1L, "sam", Role.CUSTOMER);
        otherCustomer = user(2L, "kim", Role.CUSTOMER);
        adjuster = user(3L, "jordan", Role.ADJUSTER);
        otherAdjuster = user(4L, "priya", Role.ADJUSTER);
        admin = user(5L, "admin", Role.ADMIN);
    }

    private static User user(Long id, String username, Role role) {
        User u = new User(username, "hash", username + " name", username + "@example.com", role);
        u.setId(id);
        return u;
    }

    private Claim claim(ClaimStatus status) {
        Claim c = new Claim("CLM-20261128-ABCDEF", "POL-123456", ClaimType.AUTO,
                "Rear-ended at a stop light", new BigDecimal("2500.00"), LocalDate.now().minusDays(3), customer);
        c.setId(10L);
        c.setStatus(status);
        return c;
    }

    private void givenUser(User u) {
        when(userRepository.findByUsername(u.getUsername())).thenReturn(Optional.of(u));
    }

    private void givenClaim(Claim c) {
        when(claimRepository.findById(c.getId())).thenReturn(Optional.of(c));
    }

    @Nested
    class Submit {

        private final CreateClaimRequest request = new CreateClaimRequest("POL-123456", ClaimType.HOME,
                "  Water damage in the kitchen  ", new BigDecimal("1200.50"), LocalDate.now().minusDays(1));

        @Test
        void createsSubmittedClaimAndHistoryEntry() {
            givenUser(customer);
            when(claimNumberGenerator.next()).thenReturn("CLM-20261128-XYZ234");
            when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> {
                Claim c = inv.getArgument(0);
                c.setId(99L);
                return c;
            });

            ClaimResponse response = claimService.submit(request, "sam");

            assertThat(response.id()).isEqualTo(99L);
            assertThat(response.claimNumber()).isEqualTo("CLM-20261128-XYZ234");
            assertThat(response.status()).isEqualTo(ClaimStatus.SUBMITTED);
            assertThat(response.description()).isEqualTo("Water damage in the kitchen");
            assertThat(response.customerUsername()).isEqualTo("sam");

            ArgumentCaptor<ClaimStatusHistory> history = ArgumentCaptor.forClass(ClaimStatusHistory.class);
            verify(historyRepository).save(history.capture());
            assertThat(history.getValue().getFromStatus()).isNull();
            assertThat(history.getValue().getToStatus()).isEqualTo(ClaimStatus.SUBMITTED);
            assertThat(meterRegistry.counter("claims.submitted", "type", "HOME").count()).isEqualTo(1.0);
        }

        @Test
        void rejectsNonCustomer() {
            givenUser(adjuster);
            assertThatThrownBy(() -> claimService.submit(request, "jordan"))
                    .isInstanceOf(ForbiddenOperationException.class);
            verify(claimRepository, never()).save(any());
        }

        @Test
        void unknownUserIsNotFound() {
            when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
            assertThatThrownBy(() -> claimService.submit(request, "ghost"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    class View {

        @Test
        void ownerCanView() {
            givenUser(customer);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            assertThat(claimService.get(10L, "sam").claimNumber()).isEqualTo("CLM-20261128-ABCDEF");
        }

        @Test
        void otherCustomerCannotView() {
            givenUser(otherCustomer);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            assertThatThrownBy(() -> claimService.get(10L, "kim"))
                    .isInstanceOf(ForbiddenOperationException.class);
        }

        @Test
        void unassignedAdjusterCannotView() {
            givenUser(otherAdjuster);
            Claim c = claim(ClaimStatus.UNDER_REVIEW);
            c.setAssignedAdjuster(adjuster);
            givenClaim(c);
            assertThatThrownBy(() -> claimService.get(10L, "priya"))
                    .isInstanceOf(ForbiddenOperationException.class);
        }

        @Test
        void adminCanViewAnything() {
            givenUser(admin);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            assertThat(claimService.get(10L, "admin")).isNotNull();
        }

        @Test
        void missingClaimIsNotFound() {
            givenUser(admin);
            when(claimRepository.findById(404L)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> claimService.get(404L, "admin"))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("404");
        }

        @Test
        void listScopesResultsByRole() {
            PageRequest pageable = PageRequest.of(0, 20);
            givenUser(customer);
            when(claimRepository.findByCustomer(customer, pageable))
                    .thenReturn(new PageImpl<>(List.of(claim(ClaimStatus.SUBMITTED)), pageable, 1));

            PageResponse<ClaimResponse> page = claimService.list("sam", null, pageable);

            assertThat(page.totalElements()).isEqualTo(1);
            verify(claimRepository, never()).findAll(pageable);
        }
    }

    @Nested
    class Update {

        private final UpdateClaimRequest request =
                new UpdateClaimRequest("Updated description with more detail", new BigDecimal("3000.00"));

        @Test
        void ownerCanEditSubmittedClaim() {
            givenUser(customer);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            ClaimResponse r = claimService.update(10L, request, "sam");
            assertThat(r.amountClaimed()).isEqualByComparingTo("3000.00");
            assertThat(r.status()).isEqualTo(ClaimStatus.SUBMITTED);
        }

        @Test
        void editingInfoRequestedClaimSendsItBackToReview() {
            givenUser(customer);
            givenClaim(claim(ClaimStatus.INFO_REQUESTED));
            ClaimResponse r = claimService.update(10L, request, "sam");
            assertThat(r.status()).isEqualTo(ClaimStatus.UNDER_REVIEW);
            verify(historyRepository).save(any(ClaimStatusHistory.class));
        }

        @Test
        void cannotEditClaimUnderReview() {
            givenUser(customer);
            givenClaim(claim(ClaimStatus.UNDER_REVIEW));
            assertThatThrownBy(() -> claimService.update(10L, request, "sam"))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void nonOwnerCannotEdit() {
            givenUser(otherCustomer);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            assertThatThrownBy(() -> claimService.update(10L, request, "kim"))
                    .isInstanceOf(ForbiddenOperationException.class);
        }
    }

    @Nested
    class Assign {

        @Test
        void assignsActiveAdjuster() {
            givenClaim(claim(ClaimStatus.SUBMITTED));
            when(userRepository.findById(3L)).thenReturn(Optional.of(adjuster));
            assertThat(claimService.assign(10L, 3L, "admin").assignedAdjusterUsername()).isEqualTo("jordan");
        }

        @Test
        void rejectsNonAdjuster() {
            givenClaim(claim(ClaimStatus.SUBMITTED));
            when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
            assertThatThrownBy(() -> claimService.assign(10L, 1L, "admin"))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void rejectsInactiveAdjuster() {
            adjuster.setActive(false);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            when(userRepository.findById(3L)).thenReturn(Optional.of(adjuster));
            assertThatThrownBy(() -> claimService.assign(10L, 3L, "admin"))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void cannotAssignClosedClaim() {
            givenClaim(claim(ClaimStatus.PAID));
            assertThatThrownBy(() -> claimService.assign(10L, 3L, "admin"))
                    .isInstanceOf(BusinessRuleException.class);
        }
    }

    @Nested
    class ChangeStatus {

        private Claim assigned(ClaimStatus status) {
            Claim c = claim(status);
            c.setAssignedAdjuster(adjuster);
            givenClaim(c);
            return c;
        }

        @Test
        void assignedAdjusterStartsReview() {
            givenUser(adjuster);
            assigned(ClaimStatus.SUBMITTED);
            ClaimResponse r = claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.UNDER_REVIEW, null, null), "jordan");
            assertThat(r.status()).isEqualTo(ClaimStatus.UNDER_REVIEW);
            verify(historyRepository).save(any(ClaimStatusHistory.class));
            assertThat(meterRegistry.counter("claims.status.transitions", "from", "SUBMITTED", "to", "UNDER_REVIEW")
                    .count()).isEqualTo(1.0);
        }

        @Test
        void cannotStartReviewWithoutAdjuster() {
            givenUser(admin);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.UNDER_REVIEW, null, null), "admin"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Assign an adjuster");
        }

        @Test
        void approveSetsApprovedAmount() {
            givenUser(adjuster);
            assigned(ClaimStatus.UNDER_REVIEW);
            ClaimResponse r = claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.APPROVED, "Covered under collision", new BigDecimal("2000.00")),
                    "jordan");
            assertThat(r.status()).isEqualTo(ClaimStatus.APPROVED);
            assertThat(r.amountApproved()).isEqualByComparingTo("2000.00");
            assertThat(r.decisionNotes()).isEqualTo("Covered under collision");
        }

        @Test
        void approveRequiresAmount() {
            givenUser(adjuster);
            assigned(ClaimStatus.UNDER_REVIEW);
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.APPROVED, null, null), "jordan"))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void approvedAmountCannotExceedClaimed() {
            givenUser(adjuster);
            assigned(ClaimStatus.UNDER_REVIEW);
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.APPROVED, null, new BigDecimal("9999.00")), "jordan"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("cannot exceed");
        }

        @Test
        void rejectRequiresNote() {
            givenUser(adjuster);
            assigned(ClaimStatus.UNDER_REVIEW);
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.REJECTED, "  ", null), "jordan"))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void invalidTransitionIsRejected() {
            givenUser(adjuster);
            assigned(ClaimStatus.SUBMITTED);
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.APPROVED, null, new BigDecimal("10")), "jordan"))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }

        @Test
        void adjusterNotAssignedIsForbidden() {
            givenUser(otherAdjuster);
            assigned(ClaimStatus.UNDER_REVIEW);
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.REJECTED, "No coverage", null), "priya"))
                    .isInstanceOf(ForbiddenOperationException.class);
        }

        @Test
        void customerCannotChangeStatus() {
            givenUser(customer);
            givenClaim(claim(ClaimStatus.SUBMITTED));
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.UNDER_REVIEW, null, null), "sam"))
                    .isInstanceOf(ForbiddenOperationException.class);
        }

        @Test
        void onlyAdminCanMarkPaid() {
            givenUser(adjuster);
            assigned(ClaimStatus.APPROVED);
            assertThatThrownBy(() -> claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.PAID, null, null), "jordan"))
                    .isInstanceOf(ForbiddenOperationException.class);
        }

        @Test
        void adminMarksPaid() {
            givenUser(admin);
            assigned(ClaimStatus.APPROVED);
            assertThat(claimService.changeStatus(10L,
                    new StatusChangeRequest(ClaimStatus.PAID, "Payment sent", null), "admin").status())
                    .isEqualTo(ClaimStatus.PAID);
        }
    }
}
