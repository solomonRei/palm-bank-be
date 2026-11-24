package com.palm.iam.web.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Business error with a machine-readable {@code code} and the HTTP status it maps to. */
@Getter
public class IamException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public IamException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static IamException notFound(String code, String message) {
        return new IamException(HttpStatus.NOT_FOUND, code, message);
    }

    public static IamException badRequest(String message) {
        return new IamException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }

    public static IamException conflict(String code, String message) {
        return new IamException(HttpStatus.CONFLICT, code, message);
    }
}
