package com.srikar.claims.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Converts exceptions into {@link ApiError} responses and writes one structured log line per failure.
 *
 * <p>Log format (parsed by the incident-monitoring tool):
 * {@code errorCode=<CODE> status=<HTTP> path=<URI> message="<text>"}
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApi(ApiException ex, HttpServletRequest req) {
        return respond(ex.getErrorCode(), ex.getMessage(), req, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fields.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        ErrorCode code = ErrorCode.VALIDATION_FAILED;
        logWarn(code, req, "fields=" + fields.keySet());
        ApiError body = new ApiError(Instant.now(), code.status().value(), code.name(),
                "Request validation failed", req.getRequestURI(), fields);
        return ResponseEntity.status(code.status()).body(body);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> handleMalformed(Exception ex, HttpServletRequest req) {
        return respond(ErrorCode.MALFORMED_REQUEST, "Request body or parameter is malformed", req, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest req) {
        return respond(ErrorCode.ACCESS_DENIED, "You do not have permission to perform this action", req, null);
    }

    /** More specific than DataAccessException, so Spring picks this handler for version conflicts. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleConcurrentUpdate(OptimisticLockingFailureException ex,
                                                           HttpServletRequest req) {
        return respond(ErrorCode.CONCURRENT_MODIFICATION,
                "The claim was changed by someone else. Reload it and try again.", req, null);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleTooLarge(MaxUploadSizeExceededException ex, HttpServletRequest req) {
        return respond(ErrorCode.PAYLOAD_TOO_LARGE, "File is too large (max 10 MB)", req, null);
    }

    @ExceptionHandler({DataAccessException.class, CannotCreateTransactionException.class})
    public ResponseEntity<ApiError> handleDatabase(Exception ex, HttpServletRequest req) {
        return respond(ErrorCode.DATABASE_UNAVAILABLE,
                "The service is temporarily unavailable. Please retry shortly.", req, ex);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest req) {
        // Spring MVC's own client errors (unknown URL, wrong HTTP method, missing parameter, ...) implement
        // ErrorResponse and carry the right 4xx status. They must not be reported as 500s.
        if (ex instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            return respond(mapClientError(errorResponse.getStatusCode().value()),
                    clientErrorMessage(errorResponse.getStatusCode().value()), req, null);
        }
        return respond(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred", req, ex);
    }

    private static ErrorCode mapClientError(int status) {
        return switch (status) {
            case 404 -> ErrorCode.ENDPOINT_NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default -> ErrorCode.MALFORMED_REQUEST;
        };
    }

    private static String clientErrorMessage(int status) {
        return switch (status) {
            case 404 -> "No endpoint matches this path";
            case 405 -> "HTTP method not supported for this endpoint";
            case 415 -> "Content type not supported; use application/json";
            default -> "Request is invalid";
        };
    }

    private ResponseEntity<ApiError> respond(ErrorCode code, String message, HttpServletRequest req, Exception cause) {
        if (code.status().is5xxServerError()) {
            log.error("errorCode={} status={} path={} message=\"{}\"",
                    code, code.status().value(), req.getRequestURI(),
                    cause != null ? cause.getMessage() : message, cause);
        } else {
            logWarn(code, req, message);
        }
        return ResponseEntity.status(code.status()).body(ApiError.of(code, message, req.getRequestURI()));
    }

    private void logWarn(ErrorCode code, HttpServletRequest req, String message) {
        log.warn("errorCode={} status={} path={} message=\"{}\"",
                code, code.status().value(), req.getRequestURI(), message);
    }
}
