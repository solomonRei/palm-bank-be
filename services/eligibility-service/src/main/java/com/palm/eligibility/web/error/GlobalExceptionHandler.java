package com.palm.eligibility.web.error;

import com.palm.common.exceptions.BusinessException;
import com.palm.domain.model.IllegalStatusTransitionException;
import com.palm.domain.order.IllegalOrderTransitionException;
import com.palm.eligibility.client.RemoteServiceException;
import com.palm.eligibility.service.ServiceException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.stream.Collectors;

/** Uniform error body {timestamp, status, code, message, path} - the same shape as IAM and EsPortfolio. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    public record ErrorBody(Instant timestamp, int status, String code, String message, String path) {
    }

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ErrorBody> business(BusinessException ex, HttpServletRequest req) {
        return body(ex.getErrorCode().getHttpStatus(), ex.getErrorCode().name(), ex.getMessage(), req);
    }

    @ExceptionHandler(IllegalStatusTransitionException.class)
    ResponseEntity<ErrorBody> transition(IllegalStatusTransitionException ex, HttpServletRequest req) {
        return body(409, "ILLEGAL_STATUS_TRANSITION", ex.getMessage(), req);
    }

    @ExceptionHandler(IllegalOrderTransitionException.class)
    ResponseEntity<ErrorBody> orderTransition(IllegalOrderTransitionException ex, HttpServletRequest req) {
        return body(409, "ILLEGAL_STATUS_TRANSITION", ex.getMessage(), req);
    }

    @ExceptionHandler(ServiceException.class)
    ResponseEntity<ErrorBody> service(ServiceException ex, HttpServletRequest req) {
        return body(ex.getStatus(), ex.getCode(), ex.getMessage(), req);
    }

    @ExceptionHandler(RemoteServiceException.class)
    ResponseEntity<ErrorBody> remote(RemoteServiceException ex, HttpServletRequest req) {
        int status = ex.getStatus() >= 400 && ex.getStatus() < 500 ? ex.getStatus() : 502;
        return body(status, ex.getCode(), ex.getMessage(), req);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ErrorBody> optimistic(OptimisticLockingFailureException ex, HttpServletRequest req) {
        return body(409, "CONCURRENT_MODIFICATION", "The order was modified concurrently, retry", req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> invalid(MethodArgumentNotValidException ex, HttpServletRequest req) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage()).collect(Collectors.joining("; "));
        return body(400, "INVALID_REQUEST", msg, req);
    }

    @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class,
            MissingRequestHeaderException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorBody> badRequest(Exception ex, HttpServletRequest req) {
        return body(400, "INVALID_REQUEST", ex.getMessage(), req);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unexpected(Exception ex, HttpServletRequest req) {
        if (ex instanceof ErrorResponse spring) { // 404 no route, 405, 415 ... keep Spring's status
            int status = spring.getStatusCode().value();
            return body(status, org.springframework.http.HttpStatus.valueOf(status).name(), ex.getMessage(), req);
        }
        log.error("Unexpected error on {}", req.getRequestURI(), ex);
        return body(500, "INTERNAL_SERVER_ERROR", "An unexpected error occurred", req);
    }

    private static ResponseEntity<ErrorBody> body(int status, String code, String message, HttpServletRequest req) {
        return ResponseEntity.status(status).body(new ErrorBody(Instant.now(), status, code, message, req.getRequestURI()));
    }
}
