package com.srikar.claims.web;

import com.srikar.claims.config.RequestLoggingFilter;
import com.srikar.claims.security.AuthService;
import com.srikar.claims.service.UserService;
import com.srikar.claims.web.dto.LoginRequest;
import com.srikar.claims.web.dto.LoginResponse;
import com.srikar.claims.web.dto.RegisterRequest;
import com.srikar.claims.web.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final UserService userService;
    private final AuthService authService;

    public AuthController(UserService userService, AuthService authService) {
        this.userService = userService;
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "Log in with username and password; returns a JWT access token")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        // Record the attempted username in the access log, so failed-login spikes show which account is targeted.
        httpRequest.setAttribute(RequestLoggingFilter.USER_ATTRIBUTE, request.username());
        return authService.login(request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a new customer account")
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(userService.registerCustomer(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Return the currently authenticated user (used by the UI to log in)")
    public UserResponse me(Principal principal) {
        return UserResponse.from(userService.getByUsername(principal.getName()));
    }
}
