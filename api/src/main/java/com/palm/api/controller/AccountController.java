package com.palm.api.controller;

import com.palm.api.exceptionHandler.ErrorResponse;
import com.palm.api.responses.AccountResponse;
import com.palm.api.responses.AssetResponse;
import com.palm.domain.AccountService;
import com.palm.domain.model.request.AccountRequest;
import com.palm.domain.model.request.AccountStatusRequest;
import com.palm.domain.model.request.AssetStatusRequest;
import com.palm.domain.model.request.PositionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Tag(name = "1. Accounts and assets", description = "Training accounts, positions and the asset catalogue")
public class AccountController {

    private final AccountService accountService;

    @Operation(summary = "List training accounts with their positions")
    @GetMapping("/api/accounts")
    public List<AccountResponse> getAccounts() {
        return accountService.getAccounts().stream().map(AccountResponse::from).toList();
    }

    @Operation(summary = "Get an account and its positions")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Account found"),
            @ApiResponse(responseCode = "404", description = "Account not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/api/accounts/{id}")
    public AccountResponse getAccount(@PathVariable("id") Long id) {
        return AccountResponse.from(accountService.getAccount(id));
    }

    @Operation(summary = "Create a training account", description = "Use fictional aliases only. The account is created ACTIVE and empty.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Account created"),
            @ApiResponse(responseCode = "400", description = "Invalid payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/api/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse createAccount(@Valid @RequestBody AccountRequest request) {
        return AccountResponse.from(accountService.createAccount(request));
    }

    @Operation(summary = "Set the training quantity of an asset on an account",
            description = "Creates the position if it does not exist. Cash: max 2 decimals, securities: whole units.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Position updated"),
            @ApiResponse(responseCode = "400", description = "Invalid quantity",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Account or asset not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/api/accounts/{id}/positions/{assetCode}")
    public AccountResponse setPosition(@PathVariable("id") Long id, @PathVariable("assetCode") String assetCode,
                                       @Valid @RequestBody PositionRequest request) {
        return AccountResponse.from(accountService.setPosition(id, assetCode.toUpperCase(), request.quantity()));
    }

    @Operation(summary = "Change account status (ACTIVE / FROZEN / CLOSED)")
    @PutMapping("/api/accounts/{id}/status")
    public AccountResponse changeStatus(@PathVariable("id") Long id, @Valid @RequestBody AccountStatusRequest request) {
        return AccountResponse.from(accountService.changeStatus(id, request.status()));
    }

    @Operation(summary = "Suspend / re-activate an asset (trading halt demo)",
            description = "Transfers of a SUSPENDED asset are rejected with ASSET_SUSPENDED.")
    @PutMapping("/api/assets/{code}/status")
    public AssetResponse changeAssetStatus(@PathVariable("code") String code, @Valid @RequestBody AssetStatusRequest request) {
        return AssetResponse.from(accountService.changeAssetStatus(code.toUpperCase(), request.status()));
    }

    @Operation(summary = "List supported assets (cash currencies and fictional securities)")
    @GetMapping("/api/assets")
    public List<AssetResponse> getAssets() {
        return accountService.getAssets().stream().map(AssetResponse::from).toList();
    }
}
