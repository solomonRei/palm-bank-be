package com.palm.common.exceptions;

public class AccountException extends BusinessException {
    public AccountException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
