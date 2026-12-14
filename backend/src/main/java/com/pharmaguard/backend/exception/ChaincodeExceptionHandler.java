package com.pharmaguard.backend.exception;

import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.CommitStatusException;
import org.hyperledger.fabric.client.EndorseException;
import org.hyperledger.fabric.client.GatewayException;
import org.hyperledger.fabric.client.SubmitException;
import org.hyperledger.fabric.protos.peer.TxValidationCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.HashMap;
import java.util.Map;

@ControllerAdvice
public class ChaincodeExceptionHandler {

    @ExceptionHandler(EndorseException.class)
    public ResponseEntity<Map<String, String>> handleEndorseException(EndorseException ex) {
        String detailsStr = ex.getDetails() != null ? ex.getDetails().toString() : "";
        String combined = (ex.getMessage() != null ? ex.getMessage() : "") + " " + detailsStr;
        ResponseEntity<Map<String, String>> mapped = mapChaincodeRejection(combined, detailsStr);
        if (mapped != null) {
            return mapped;
        }

        return buildResponse(HttpStatus.BAD_REQUEST, "Endorsement Failed", ex.getMessage() + " | DETAILS: " + detailsStr);
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDeniedException(org.springframework.security.access.AccessDeniedException ex) {
        Map<String, String> body = new HashMap<>();
        body.put("error", "Forbidden: " + ex.getMessage());
        body.put("status", "403");
        return new ResponseEntity<>(body, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(SubmitException.class)
    public ResponseEntity<Map<String, String>> handleSubmitException(SubmitException ex) {
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Transaction Submit Failed", ex.getMessage());
    }

    @ExceptionHandler(CommitStatusException.class)
    public ResponseEntity<Map<String, String>> handleCommitStatusException(CommitStatusException ex) {
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Transaction Commit Status Error", ex.getMessage());
    }

    @ExceptionHandler(CommitException.class)
    public ResponseEntity<Map<String, String>> handleCommitException(CommitException ex) {
        String message = ex.getMessage() != null ? ex.getMessage() : "";
        TxValidationCode code = ex.getCode();
        if (code == TxValidationCode.MVCC_READ_CONFLICT
                || code == TxValidationCode.PHANTOM_READ_CONFLICT
                || containsAny(message, "MVCC_READ_CONFLICT", "PHANTOM_READ_CONFLICT")) {
            return buildResponse(HttpStatus.CONFLICT, "Conflict: Concurrent ledger modification detected", message);
        }
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Transaction Commit Failed", message);
    }

    @ExceptionHandler(GatewayException.class)
    public ResponseEntity<Map<String, String>> handleGatewayException(GatewayException ex) {
        String message = ex.getMessage() != null ? ex.getMessage() : "";
        ResponseEntity<Map<String, String>> mapped = mapChaincodeRejection(message, message);
        if (mapped != null) {
            return mapped;
        }
        if (message.contains("not found")) {
            return buildResponse(HttpStatus.NOT_FOUND, "Not Found: Package does not exist", message);
        }
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Gateway Error", message);
    }

    private ResponseEntity<Map<String, String>> mapChaincodeRejection(String combined, String details) {
        if (containsAny(combined, "already exists", "PACKAGE_ALREADY_EXISTS")) {
            return buildResponse(HttpStatus.CONFLICT, "Conflict: Package already exists", details);
        }
        if (containsAny(combined, "does not exist", "PACKAGE_NOT_FOUND")) {
            return buildResponse(HttpStatus.NOT_FOUND, "Not Found: Package does not exist", details);
        }
        if (containsAny(combined, "STALE_OWNER_PRECONDITION", "STALE_STATE_PRECONDITION", "State update rejected", "stale owner", "stale state")) {
            return buildResponse(HttpStatus.CONFLICT, "Conflict: Stale package precondition", details);
        }
        if (containsAny(combined, "Transfer rejected", "UNAUTHORIZED_TRANSFER", "SELF_TRANSFER_REJECTED", "PACKAGE_NON_TRANSFERABLE")) {
            String title = containsAny(combined, "is owned by", "UNAUTHORIZED_TRANSFER")
                    ? "Conflict: Unauthorized transfer"
                    : "Conflict: Transfer rejected";
            return buildResponse(HttpStatus.CONFLICT, title, details);
        }
        if (containsAny(combined, "Invalid transition", "INVALID_STATE_TRANSITION", "PACKAGE_RECALLED", "PACKAGE_EXPIRED", "PACKAGE_BLOCKED")) {
            return buildResponse(HttpStatus.BAD_REQUEST, "Bad Request: Invalid state transition", details);
        }
        if (containsAny(combined, "Invalid input", "Invalid dates", "Invalid state", "INVALID_INPUT", "INVALID_DATE", "INVALID_DATES", "INVALID_STATE")) {
            return buildResponse(HttpStatus.BAD_REQUEST, "Bad Request: Invalid chaincode input", details);
        }
        return null;
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(IllegalArgumentException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Invalid Input", ex.getMessage());
    }

    // ── Consumer Reporting exceptions ──────────────────────────────────────────

    @ExceptionHandler(PackageNotFoundException.class)
    public ResponseEntity<Map<String, String>> handlePackageNotFound(PackageNotFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, "Package Not Found", ex.getMessage());
    }

    @ExceptionHandler(OrganizationNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleOrganizationNotFound(OrganizationNotFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, "Organization Not Found", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .findFirst()
                .orElse("Request validation failed");
        return buildResponse(HttpStatus.BAD_REQUEST, "Validation Failed", message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Malformed Request", "Invalid or unreadable JSON request body");
    }

    @ExceptionHandler({
        MissingServletRequestParameterException.class,
        MissingServletRequestPartException.class,
        MethodArgumentTypeMismatchException.class,
        MaxUploadSizeExceededException.class
    })
    public ResponseEntity<Map<String, String>> handleBadRequestBindingExceptions(Exception ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Invalid Request", ex.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNoResourceFound(NoResourceFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, "Not Found", "Requested resource does not exist");
    }

    @ExceptionHandler(ReportNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleReportNotFound(ReportNotFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, "Report Not Found", ex.getMessage());
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String, String>> handleRateLimitExceeded(RateLimitExceededException ex) {
        return buildResponse(HttpStatus.TOO_MANY_REQUESTS, "Rate Limit Exceeded", ex.getMessage());
    }

    @ExceptionHandler(OtpRateLimitExceededException.class)
    public ResponseEntity<Map<String, String>> handleOtpRateLimitExceeded(OtpRateLimitExceededException ex) {
        return buildResponse(HttpStatus.TOO_MANY_REQUESTS, "Rate Limit Exceeded", ex.getMessage());
    }

    @ExceptionHandler(InvalidPhotoException.class)
    public ResponseEntity<Map<String, String>> handleInvalidPhoto(InvalidPhotoException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Invalid Photo", ex.getMessage());
    }

    @ExceptionHandler(InvalidOtpException.class)
    public ResponseEntity<Map<String, String>> handleInvalidOtp(InvalidOtpException ex) {
        return buildResponse(HttpStatus.UNAUTHORIZED, "Invalid OTP", ex.getMessage());
    }
    
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException ex) {
        return buildResponse(HttpStatus.UNAUTHORIZED, "Invalid Credentials", ex.getMessage());
    }

    @ExceptionHandler(OrganizationNotApprovedException.class)
    public ResponseEntity<Map<String, String>> handleOrganizationNotApproved(OrganizationNotApprovedException ex) {
        return buildResponse(HttpStatus.FORBIDDEN, "Organization Not Approved", ex.getMessage());
    }

    @ExceptionHandler(PackageStateConflictException.class)
    public ResponseEntity<Map<String, String>> handlePackageStateConflict(PackageStateConflictException ex) {
        return buildResponse(HttpStatus.CONFLICT, "Conflict: Package state or ownership conflict", ex.getMessage());
    }

    @ExceptionHandler(DuplicateOrganizationException.class)
    public ResponseEntity<Map<String, String>> handleDuplicateOrganization(DuplicateOrganizationException ex) {
        return buildResponse(HttpStatus.CONFLICT, "Conflict: Organization registration conflict", ex.getMessage());
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrityViolation(org.springframework.dao.DataIntegrityViolationException ex) {
        return buildResponse(HttpStatus.CONFLICT, "Conflict: Resource already exists", "The request conflicts with an existing registered record");
    }

    private ResponseEntity<Map<String, String>> buildResponse(HttpStatus status, String error, String details) {
        Map<String, String> body = new HashMap<>();
        body.put("error", error);
        body.put("details", details != null ? details : "No details available");
        return new ResponseEntity<>(body, status);
    }
}
