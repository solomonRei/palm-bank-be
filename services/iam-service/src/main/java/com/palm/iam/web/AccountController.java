package com.palm.iam.web;

import com.palm.iam.model.RestrictionCode;
import com.palm.iam.service.AccountService;
import com.palm.iam.web.dto.AccountInfo;
import com.palm.iam.web.dto.CreateAccountRequest;
import com.palm.iam.web.dto.RestrictionRequest;
import com.palm.iam.web.dto.StatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Accounts", description = "Accounts, registration types, owners and restrictions")
@RestController
@RequestMapping("/api/iam/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @GetMapping
    public List<AccountInfo> list() {
        return accountService.list();
    }

    @GetMapping("/{id}")
    public AccountInfo get(@PathVariable Long id) {
        return accountService.get(id);
    }

    @Operation(summary = "Create an account; the number is generated when not given")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountInfo create(@Valid @RequestBody CreateAccountRequest request) {
        return accountService.create(request);
    }

    @PutMapping("/{id}/status")
    public AccountInfo changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return accountService.changeStatus(id, request.status());
    }

    @PostMapping("/{id}/restrictions")
    public AccountInfo addRestriction(@PathVariable Long id, @Valid @RequestBody RestrictionRequest request) {
        return accountService.addRestriction(id, request.code(), request.reason());
    }

    @DeleteMapping("/{id}/restrictions/{code}")
    public AccountInfo removeRestriction(@PathVariable Long id, @PathVariable RestrictionCode code) {
        return accountService.removeRestriction(id, code);
    }
}
