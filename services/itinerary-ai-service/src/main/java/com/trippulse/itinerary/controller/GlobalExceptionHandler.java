package com.trippulse.itinerary.controller;

import com.trippulse.itinerary.config.CorrelationIdFilter;
import com.trippulse.itinerary.dto.ErrorResponse;
import com.trippulse.itinerary.service.ItineraryNotFoundException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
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

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleBodyValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<String> details = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .toList();
        return build(HttpStatus.BAD_REQUEST, "ITINERARY_VALIDATION_ERROR",
                "Invalid request payload.", details, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<String> details = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .toList();
        return build(HttpStatus.BAD_REQUEST, "ITINERARY_VALIDATION_ERROR",
                "Invalid request parameters.", details, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(
            HandlerMethodValidationException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "ITINERARY_VALIDATION_ERROR",
                "Invalid request parameters.", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "ITINERARY_MALFORMED_JSON",
                "Malformed JSON request body.", List.of(ex.getMostSpecificCause().getMessage()), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "ITINERARY_INVALID_PARAMETER",
                "Invalid value for parameter: " + ex.getName(), List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(ItineraryNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            ItineraryNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "ITINERARY_NOT_FOUND",
                ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponse> handleDatabaseError(
            DataAccessException ex, HttpServletRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "ITINERARY_DATABASE_UNAVAILABLE",
                "Itinerary database is unavailable.", List.of(ex.getMostSpecificCause().getMessage()), request);
    }

    @ExceptionHandler(CallNotPermittedException.class)
    public ResponseEntity<ErrorResponse> handleCircuitOpen(
            CallNotPermittedException ex, HttpServletRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "ITINERARY_CIRCUIT_OPEN",
                "Upstream LLM circuit breaker is open.", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<ErrorResponse> handleResourceAccess(
            ResourceAccessException ex, HttpServletRequest request) {
        if (ex.getCause() instanceof SocketTimeoutException) {
            return build(HttpStatus.GATEWAY_TIMEOUT, "ITINERARY_UPSTREAM_TIMEOUT",
                    "Upstream LLM provider timed out.", List.of(ex.getMessage()), request);
        }
        return build(HttpStatus.SERVICE_UNAVAILABLE, "ITINERARY_UPSTREAM_UNAVAILABLE",
                "Upstream LLM provider is unavailable.", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ErrorResponse> handleRestClient(
            RestClientException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_GATEWAY, "ITINERARY_UPSTREAM_ERROR",
                "Upstream LLM provider returned an invalid response.", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
            Exception ex, HttpServletRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred.", List.of(), request);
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
