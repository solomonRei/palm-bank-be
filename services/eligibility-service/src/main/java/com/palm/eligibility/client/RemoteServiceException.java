package com.palm.eligibility.client;

import lombok.Getter;

/** A dependent service answered with an error; {@code code} is the machine code from its error body. */
@Getter
public class RemoteServiceException extends RuntimeException {

    private final String service;
    private final int status;
    private final String code;

    public RemoteServiceException(String service, int status, String code, String message) {
        super(service + " responded " + status + " " + code + ": " + message);
        this.service = service;
        this.status = status;
        this.code = code;
    }

    public boolean isNotFound() {
        return status == 404;
    }
}
