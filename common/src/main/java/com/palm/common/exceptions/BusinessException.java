package com.palm.common.exceptions;

import lombok.Getter;

/** Base class for expected business errors; mapped to an HTTP status through {@link ErrorCode}. */
@Getter
public class BusinessException extends RuntimeException {
    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }
}
