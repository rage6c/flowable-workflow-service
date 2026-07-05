package com.ocbc.infinity.workflowengine.exception;

import java.time.Instant;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> handleApiException(ApiException exception) {
        var body = new ErrorResponse(
                Instant.now(),
                null,
                exception.getErrorCode(),
                exception.getMessage(),
                List.of()
        );
        return ResponseEntity.status(exception.getStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException exception) {
        var details = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .toList();
        var body = new ErrorResponse(
                Instant.now(),
                null,
                ErrorCode.BUSINESS_VALIDATION_FAILED,
                "Request validation failed",
                details
        );
        return ResponseEntity.unprocessableEntity().body(body);
    }
}
