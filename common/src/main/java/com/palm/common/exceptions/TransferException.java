package com.palm.common.exceptions;

public class TransferException extends BusinessException {
    public TransferException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public TransferException(ErrorCode errorCode) {
        super(errorCode);
    }
}
