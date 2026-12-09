package com.srikar.claims.security;

import com.srikar.claims.domain.Role;
import com.srikar.claims.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef0123456789";
    private final JwtConfig config = new JwtConfig();
    private final JwtProperties props = new JwtProperties(SECRET, "claims-api", 30);

    private TokenService tokenService(Clock clock) {
        return new TokenService(config.jwtEncoder(config.jwtSigningKey(props)), props, clock);
    }

    private JwtDecoder decoder(String secret) {
        return config.jwtDecoder(config.jwtSigningKey(new JwtProperties(secret, "claims-api", 30)));
    }

    private static User adjuster() {
        return new User("jordan", "hash", "Jordan", "j@example.com", Role.ADJUSTER);
    }

    @Test
    void issuedTokenRoundTripsWithSubjectRoleAndExpiry() {
        TokenService.IssuedToken token = tokenService(Clock.systemUTC()).issue(adjuster());

        Jwt jwt = decoder(SECRET).decode(token.value());
        assertThat(jwt.getSubject()).isEqualTo("jordan");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ADJUSTER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("claims-api");
        assertThat(token.expiresInSeconds()).isEqualTo(30 * 60);

        JwtAuthenticationConverter converter = config.jwtAuthenticationConverter();
        assertThat(converter.convert(jwt).getAuthorities())
                .extracting(Object::toString).containsExactly("ROLE_ADJUSTER");
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = tokenService(Clock.systemUTC()).issue(adjuster()).value();
        assertThatThrownBy(() -> decoder("a-completely-different-secret-0123456789abcd").decode(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        Clock twoHoursAgo = Clock.fixed(Instant.now().minusSeconds(7200), ZoneOffset.UTC);
        String token = tokenService(twoHoursAgo).issue(adjuster()).value();
        assertThatThrownBy(() -> decoder(SECRET).decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretsAreRefused() {
        assertThatThrownBy(() -> new JwtProperties("too-short", "x", 60))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
