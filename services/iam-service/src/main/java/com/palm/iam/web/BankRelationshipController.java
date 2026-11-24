package com.palm.iam.web;

import com.palm.iam.service.BankRelationshipService;
import com.palm.iam.web.dto.BankRelationshipResponse;
import com.palm.iam.web.dto.CreateBankRelationshipRequest;
import com.palm.iam.web.dto.MicroDepositsResponse;
import com.palm.iam.web.dto.VerifyBankRelationshipRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Bank relationships", description = "ACH bank details of an account: create, verify by micro-deposits, cancel")
@RestController
@RequestMapping("/api/iam")
@RequiredArgsConstructor
public class BankRelationshipController {

    private final BankRelationshipService service;

    @GetMapping("/accounts/{id}/bank-relationships")
    public List<BankRelationshipResponse> list(@PathVariable Long id) {
        return service.list(id);
    }

    @Operation(summary = "Link a bank account (PENDING); a name that does not match an owner is stored as REJECTED")
    @PostMapping("/accounts/{id}/bank-relationships")
    @ResponseStatus(HttpStatus.CREATED)
    public BankRelationshipResponse create(@PathVariable Long id, @Valid @RequestBody CreateBankRelationshipRequest request) {
        return service.create(id, request);
    }

    @GetMapping("/bank-relationships/{rid}")
    public BankRelationshipResponse get(@PathVariable Long rid) {
        return service.get(rid);
    }

    @Operation(summary = "Sandbox only: the two micro-deposit amounts sent to the bank account")
    @GetMapping("/bank-relationships/{rid}/sandbox/micro-deposits")
    public MicroDepositsResponse microDeposits(@PathVariable Long rid) {
        return service.microDeposits(rid);
    }

    @Operation(summary = "Confirm the micro-deposit amounts (any order); 3 failures reject the relationship")
    @PostMapping("/bank-relationships/{rid}/verify")
    public BankRelationshipResponse verify(@PathVariable Long rid, @Valid @RequestBody VerifyBankRelationshipRequest request) {
        return service.verify(rid, request.amounts());
    }

    @DeleteMapping("/bank-relationships/{rid}")
    public BankRelationshipResponse cancel(@PathVariable Long rid) {
        return service.cancel(rid);
    }
}
