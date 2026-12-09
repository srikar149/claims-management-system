package com.srikar.claims.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Writes one access-log line per request in key=value form, e.g.
 * {@code requestId=ab12cd34 method=GET path=/api/claims status=200 durationMs=14 user=jdoe}.
 * The incident-monitoring tool parses these lines to detect error spikes and slow responses.
 *
 * <p>The username comes from the {@link #USER_ATTRIBUTE} request attribute, set after the JWT is verified
 * (or by the login endpoint for the attempted username). Tokens and passwords are never logged.
 */
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);
    static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String USER_ATTRIBUTE = "claims.log.user";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = sanitize(request.getHeader(REQUEST_ID_HEADER));
        if (requestId == null) {
            requestId = UUID.randomUUID().toString().substring(0, 8);
        }
        MDC.put("requestId", requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);

        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - start) / 1_000_000;
            String path = request.getRequestURI();
            String line = "requestId={} method={} path={} status={} durationMs={} user={}";
            Object[] args = {requestId, request.getMethod(), path, response.getStatus(), durationMs,
                    resolveUser(request)};
            if (path.startsWith("/actuator")) {
                log.debug(line, args); // keep health checks and metric scrapes out of the main log
            } else {
                log.info(line, args);
            }
            MDC.remove("requestId");
        }
    }

    static String resolveUser(HttpServletRequest request) {
        Object user = request.getAttribute(USER_ATTRIBUTE);
        String cleaned = user == null ? null : sanitize(user.toString());
        return cleaned == null ? "anonymous" : cleaned;
    }

    /** Prevent log injection: allow only a safe character set and cap the length. */
    static String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String cleaned = value.replaceAll("[^A-Za-z0-9._@-]", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > 50 ? cleaned.substring(0, 50) : cleaned;
    }
}
