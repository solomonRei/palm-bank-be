package com.palm.iam.web;

import com.palm.iam.service.AccountConfigurationService;
import com.palm.iam.web.dto.AccountConfigurationPatchRequest;
import com.palm.iam.web.dto.AccountConfigurationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Account configuration", description = "Money-movement switches of an account (ACH, journals, securities transfers)")
@RestController
@RequestMapping("/api/iam/accounts/{id}/configuration")
@RequiredArgsConstructor
public class AccountConfigurationController {

    private final AccountConfigurationService service;

    @GetMapping
    public AccountConfigurationResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Change switches; caller must be an active Home Office user (else 403 HO_REQUIRED)")
    @PatchMapping
    public AccountConfigurationResponse patch(@PathVariable Long id, @Valid @RequestBody AccountConfigurationPatchRequest request) {
        return service.patch(id, request);
    }
}
