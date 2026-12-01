package com.palm.eligibility.service;

import lombok.Getter;

/** Error of this service that is not one of the shared {@code ErrorCode}s. */
@Getter
public class ServiceException extends RuntimeException {

    private final int status;
    private final String code;

    public ServiceException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ServiceException dependencyUnavailable(String service, String detail) {
        return new ServiceException(503, "DEPENDENCY_UNAVAILABLE", service + " is unavailable: " + detail);
    }

    public static ServiceException documentRequired(String detail) {
        return new ServiceException(409, "DOCUMENT_REQUIRED", detail);
    }

    public static ServiceException approverNotAuthorized(String detail) {
        return new ServiceException(403, "APPROVER_NOT_AUTHORIZED", detail);
    }
}
