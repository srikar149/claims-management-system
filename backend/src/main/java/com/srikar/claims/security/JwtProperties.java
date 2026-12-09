package com.srikar.claims.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;

/** Settings under {@code app.jwt}. */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, String issuer, long ttlMinutes) {

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes (256 bits) for HS256");
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "claims-api";
        }
        if (ttlMinutes <= 0) {
            ttlMinutes = 60;
        }
    }
}
