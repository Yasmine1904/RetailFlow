package com.retailflow.notification.config;

import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.converter.HttpMessageNotReadableException;
@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> status(ResponseStatusException e) {
        return response(e.getStatusCode().value(),e.getReason());
    }
    @ExceptionHandler( {
        MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
        jakarta.validation.ConstraintViolationException.class, IllegalArgumentException.class
    }
    )
    ResponseEntity<?> invalid(Exception e) {
        return response(400,"Invalid request fields");
    }
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<?> conflict(Exception e) {
        return response(409,"Task changed; reload before retrying");
    }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<?> forbidden(Exception e) {
        return response(403,"Forbidden");
    }
    @ExceptionHandler({org.springframework.web.bind.MissingServletRequestParameterException.class,
        org.springframework.web.HttpRequestMethodNotSupportedException.class,
        org.springframework.web.HttpMediaTypeNotSupportedException.class,
        org.springframework.web.servlet.resource.NoResourceFoundException.class})
    ResponseEntity<?> protocol(Exception exception) {
        var error=(org.springframework.web.ErrorResponse)exception;
        int code=error.getStatusCode().value();
        return ResponseEntity.status(code).headers(error.getHeaders())
            .body(Map.of("status",code,"message",HttpStatus.valueOf(code).getReasonPhrase()));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<?> unexpected(Exception e) {
        org.slf4j.LoggerFactory.getLogger(ApiErrors.class).error("Request failed: {}", e.getClass().getSimpleName());
        return response(500,"Internal server error");
    }
    private ResponseEntity<?> response(int code,String message) {
        return ResponseEntity.status(code).body(Map.of("status",code,"message",message == null ? "Request failed" : message));
    }
}
