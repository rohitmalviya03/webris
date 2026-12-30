package com.webris.ris.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleResourceNotFound(ResourceNotFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, Object>> handleBadCredentials(BadCredentialsException ex) {
        return buildError(HttpStatus.UNAUTHORIZED, "Invalid username or password");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return buildError(HttpStatus.FORBIDDEN, "Access denied");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new java.util.LinkedHashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = error instanceof FieldError fe ? fe.getField() : error.getObjectName();
            errors.putIfAbsent(fieldName, error.getDefaultMessage());
        });
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", "Validation Failed");
        body.put("fieldErrors", errors);
        // One readable line too, so every screen can show it
        body.put("message", errors.size() == 1 ? errors.values().iterator().next()
                : "Please fix " + errors.size() + " fields: " + String.join("; ", errors.values()));
        return ResponseEntity.badRequest().body(body);
    }

    /** Body could not be read: wrong date, number or option format. Say which field. */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(org.springframework.http.converter.HttpMessageNotReadableException ex) {
        String field = null;
        if (ex.getCause() instanceof com.fasterxml.jackson.databind.JsonMappingException jm && !jm.getPath().isEmpty()) {
            field = jm.getPath().get(jm.getPath().size() - 1).getFieldName();
        }
        String msg = field != null
                ? "The value in '" + field + "' is not in the right format."
                : "Some of the form data is not in the right format.";
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", "Bad Request");
        body.put("message", msg);
        if (field != null) body.put("fieldErrors", Map.of(field, "Not in the right format"));
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(PlanRestrictionException.class)
    public ResponseEntity<Map<String, Object>> handlePlanRestriction(PlanRestrictionException ex) {
        return buildError(HttpStatus.PAYMENT_REQUIRED, ex.getMessage());
    }

    @ExceptionHandler(PaymentDueException.class)
    public ResponseEntity<Map<String, Object>> handlePaymentDue(PaymentDueException ex) {
        ResponseEntity<Map<String, Object>> r = buildError(HttpStatus.PAYMENT_REQUIRED, ex.getMessage());
        r.getBody().put("code", "PAYMENT_DUE");
        r.getBody().put("invoiceNo", ex.getInvoiceNo());
        return r;
    }

    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<Map<String, Object>> handlePayment(PaymentException ex) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(AccountDisabledException.class)
    public ResponseEntity<Map<String, Object>> handleAccountDisabled(AccountDisabledException ex) {
        return buildError(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(AccountLockedException.class)
    public ResponseEntity<Map<String, Object>> handleAccountLocked(AccountLockedException ex) {
        return buildError(HttpStatus.LOCKED, ex.getMessage());
    }

    @ExceptionHandler(RateLimitException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimit(RateLimitException ex) {
        return buildError(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /** A unique rule in the database stopped a duplicate (e.g. two people saving the same username at once). */
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicate(org.springframework.dao.DataIntegrityViolationException ex) {
        String m = String.valueOf(ex.getMostSpecificCause().getMessage()).toLowerCase();
        String what = m.contains("username") ? "This username"
                : m.contains("email") ? "This email"
                : m.contains("mobile") ? "This mobile number" : "This value";
        if (m.contains("duplicate")) {
            return buildError(HttpStatus.CONFLICT, what + " is already in use. Choose another.");
        }
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return buildError(HttpStatus.BAD_REQUEST, "The data could not be saved because it breaks a rule. Check the fields and try again.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        // A short reference shown to the user and written in the log, so the two can be matched
        String ref = Long.toString(System.currentTimeMillis() % 1_000_000_000L, 36).toUpperCase();
        log.error("Unhandled exception [ref {}]", ref, ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on the server (ref " + ref + "). Please try again; if it repeats, share this ref with support.");
    }

    private ResponseEntity<Map<String, Object>> buildError(HttpStatus status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
