package com.palm.common.exceptions;

import lombok.Getter;

/** Application error codes. Each code carries the HTTP status the API returns for it. */
@Getter
public enum ErrorCode {
    ACCOUNT_NOT_FOUND("T002", "Account not found", 404),
    INSUFFICIENT_FUNDS("T014", "Insufficient funds", 409),
    TRANSFER_NOT_FOUND("T020", "Transfer request not found", 404),
    TEMPLATE_NOT_FOUND("T021", "Transfer template not found", 404),
    ASSET_NOT_FOUND("T022", "Asset not found", 404),
    TRANSFER_NOT_ELIGIBLE("T023", "Transfer is not ELIGIBLE; run the eligibility check first", 409),
    TRANSFER_ALREADY_EXECUTED("T024", "Transfer has already been executed", 409),
    ILLEGAL_STATUS_TRANSITION("T025", "Status transition is not allowed", 409),
    CONCURRENT_MODIFICATION("T026", "The data was modified concurrently, retry the request", 409),
    INVALID_REQUEST("T027", "Invalid request", 400),
    APPROVAL_REQUIRED("T028", "Transfer requires approval by a second operator before execution", 409),
    APPROVAL_NOT_APPLICABLE("T029", "Transfer cannot be approved in its current state", 409),
    FOUR_EYES_VIOLATION("T030", "The approver must be different from the operator who created the transfer", 409),
    INTERNAL_SERVER_ERROR("T011", "An unexpected error occurred", 500);

    private final String code;
    private final String defaultMessage;
    private final int httpStatus;

    ErrorCode(String code, String defaultMessage, int httpStatus) {
        this.code = code;
        this.defaultMessage = defaultMessage;
        this.httpStatus = httpStatus;
    }
}
