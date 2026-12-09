package com.srikar.claims.security;

import com.srikar.claims.config.RequestLoggingFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Runs inside the security chain right after the JWT has been verified and records the authenticated
 * username as a request attribute, so the access log (written by RequestLoggingFilter, which runs
 * outside the security chain) can show who made the request.
 */
public class AuthenticatedUserAttributeFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            request.setAttribute(RequestLoggingFilter.USER_ATTRIBUTE, auth.getName());
        }
        chain.doFilter(request, response);
    }
}
