package com.palm.portfolio.service;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Business error with a machine-readable code and the HTTP status the API returns for it. */
@Getter
public class PortfolioException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public PortfolioException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static PortfolioException badRequest(String message) {
        return new PortfolioException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }

    public static PortfolioException assetNotFound(String code) {
        return new PortfolioException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "Asset " + code + " not found");
    }
}
