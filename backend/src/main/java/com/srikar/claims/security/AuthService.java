package com.srikar.claims.security;

import com.srikar.claims.exception.InvalidCredentialsException;
import com.srikar.claims.service.UserService;
import com.srikar.claims.web.dto.LoginRequest;
import com.srikar.claims.web.dto.LoginResponse;
import com.srikar.claims.web.dto.UserResponse;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

/** Password login -> JWT access token, with lockout after repeated failures. */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final AuthenticationManager authenticationManager;
    private final LoginAttemptService loginAttempts;
    private final TokenService tokenService;
    private final UserService userService;
    private final MeterRegistry meterRegistry;

    public AuthService(AuthenticationManager authenticationManager, LoginAttemptService loginAttempts,
                       TokenService tokenService, UserService userService, MeterRegistry meterRegistry) {
        this.authenticationManager = authenticationManager;
        this.loginAttempts = loginAttempts;
        this.tokenService = tokenService;
        this.userService = userService;
        this.meterRegistry = meterRegistry;
    }

    public LoginResponse login(LoginRequest request) {
        String username = request.username().trim().toLowerCase();
        try {
            loginAttempts.checkNotLocked(username);
        } catch (RuntimeException locked) {
            meterRegistry.counter("auth.login", "result", "locked").increment();
            throw locked;
        }
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(username, request.password()));
        } catch (AuthenticationException e) {
            loginAttempts.recordFailure(username);
            meterRegistry.counter("auth.login", "result", "failure").increment();
            throw new InvalidCredentialsException();
        }
        loginAttempts.recordSuccess(username);
        meterRegistry.counter("auth.login", "result", "success").increment();
        var user = userService.getByUsername(username);
        TokenService.IssuedToken token = tokenService.issue(user);
        log.info("event=LOGIN_SUCCEEDED user={}", username);
        return new LoginResponse(token.value(), "Bearer", token.expiresInSeconds(), UserResponse.from(user));
    }
}
