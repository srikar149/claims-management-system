package com.srikar.claims.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimStatusTest {

    @ParameterizedTest(name = "{0} -> {1} is allowed")
    @CsvSource({
            "SUBMITTED, UNDER_REVIEW",
            "UNDER_REVIEW, APPROVED",
            "UNDER_REVIEW, REJECTED",
            "UNDER_REVIEW, INFO_REQUESTED",
            "INFO_REQUESTED, UNDER_REVIEW",
            "APPROVED, PAID"
    })
    void allowsValidTransitions(ClaimStatus from, ClaimStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @CsvSource({
            "SUBMITTED, APPROVED",
            "SUBMITTED, PAID",
            "UNDER_REVIEW, PAID",
            "INFO_REQUESTED, APPROVED",
            "APPROVED, REJECTED",
            "REJECTED, UNDER_REVIEW",
            "PAID, APPROVED"
    })
    void rejectsInvalidTransitions(ClaimStatus from, ClaimStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(ClaimStatus.class)
    @DisplayName("no status can transition to null or to itself")
    void noSelfOrNullTransition(ClaimStatus status) {
        assertThat(status.canTransitionTo(null)).isFalse();
        assertThat(status.canTransitionTo(status)).isFalse();
    }

    @Test
    void terminalStates() {
        assertThat(ClaimStatus.REJECTED.isTerminal()).isTrue();
        assertThat(ClaimStatus.PAID.isTerminal()).isTrue();
        assertThat(ClaimStatus.APPROVED.isTerminal()).isFalse();
    }

    @Test
    void customerCanEditOnlyBeforeReviewOrWhenInfoRequested() {
        assertThat(ClaimStatus.SUBMITTED.isEditableByCustomer()).isTrue();
        assertThat(ClaimStatus.INFO_REQUESTED.isEditableByCustomer()).isTrue();
        assertThat(ClaimStatus.UNDER_REVIEW.isEditableByCustomer()).isFalse();
        assertThat(ClaimStatus.APPROVED.isEditableByCustomer()).isFalse();
    }
}
