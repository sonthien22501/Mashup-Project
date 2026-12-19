package com.trippulse.context.controller;

import com.trippulse.context.client.WikipediaDegradedException;
import com.trippulse.context.config.CorrelationIdFilter;
import com.trippulse.context.dto.ErrorResponse;
import com.trippulse.context.service.LocationNotFoundException;
import com.trippulse.context.service.SpotNotFoundException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<String> details = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .toList();
        return build(HttpStatus.BAD_REQUEST, "CONTEXT_INVALID_REQUEST",
                "Invalid request parameters.", details, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(
            HandlerMethodValidationException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "CONTEXT_INVALID_REQUEST",
                "Invalid request parameters.", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "CONTEXT_MISSING_PARAMETER",
                "Missing required parameter: " + ex.getParameterName(),
                List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "CONTEXT_INVALID_PARAMETER",
                "Invalid value for parameter: " + ex.getName(),
                List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(LocationNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleLocationNotFound(
            LocationNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "CONTEXT_LOCATION_NOT_FOUND",
                ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(SpotNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleSpotNotFound(
            SpotNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "CONTEXT_SPOT_NOT_FOUND",
                ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(WikipediaDegradedException.class)
    public ResponseEntity<ErrorResponse> handleWikipediaDegraded(
            WikipediaDegradedException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_GATEWAY, "CONTEXT_WIKIPEDIA_ERROR",
                ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(CallNotPermittedException.class)
    public ResponseEntity<ErrorResponse> handleCircuitOpen(
            CallNotPermittedException ex, HttpServletRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "CONTEXT_CIRCUIT_OPEN",
                "Upstream context provider circuit breaker is open.",
                List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<ErrorResponse> handleResourceAccess(
            ResourceAccessException ex, HttpServletRequest request) {
        if (ex.getCause() instanceof SocketTimeoutException) {
            return build(HttpStatus.GATEWAY_TIMEOUT, "CONTEXT_UPSTREAM_TIMEOUT",
                    "Upstream context provider timed out.",
                    List.of(ex.getMessage()), request);
        }
        return build(HttpStatus.SERVICE_UNAVAILABLE, "CONTEXT_UPSTREAM_UNAVAILABLE",
                "Upstream context provider is unavailable.",
                List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ErrorResponse> handleRestClient(
            RestClientException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_GATEWAY, "CONTEXT_UPSTREAM_ERROR",
                "Upstream context provider returned an invalid response.",
                List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
            Exception ex, HttpServletRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred.",
                List.of(), request);
    }

    private ResponseEntity<ErrorResponse> build(
            HttpStatus status, String code, String message, List<String> details, HttpServletRequest request) {
        ErrorResponse body = new ErrorResponse(code, message, details, Instant.now(), resolveCorrelationId(request));
        return ResponseEntity.status(status).body(body);
    }

    private String resolveCorrelationId(HttpServletRequest request) {
        String id = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (id != null && !id.isBlank()) {
            return id;
        }
        Object attr = request.getAttribute(CorrelationIdFilter.HEADER_NAME);
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        String header = request.getHeader(CorrelationIdFilter.HEADER_NAME);
        return (header != null && !header.isBlank()) ? header.trim() : UUID.randomUUID().toString();
    }
}
