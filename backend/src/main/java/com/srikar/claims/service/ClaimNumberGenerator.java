package com.srikar.claims.service;

import com.srikar.claims.repository.ClaimRepository;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Generates human-friendly, unique claim numbers such as {@code CLM-20261128-4F7K2Q}. */
@Component
public class ClaimNumberGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I to avoid confusion
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    private static final int MAX_ATTEMPTS = 5;

    private final ClaimRepository claimRepository;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public ClaimNumberGenerator(ClaimRepository claimRepository, Clock clock) {
        this.claimRepository = claimRepository;
        this.clock = clock;
    }

    public String next() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = "CLM-" + LocalDate.now(clock).format(DAY) + "-" + randomSuffix(6);
            if (!claimRepository.existsByClaimNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique claim number");
    }

    private String randomSuffix(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
