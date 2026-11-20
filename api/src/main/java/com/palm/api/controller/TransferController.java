package com.palm.api.controller;

import com.palm.api.exceptionHandler.ErrorResponse;
import com.palm.api.responses.AuditEventResponse;
import com.palm.api.responses.EligibilityResponse;
import com.palm.api.responses.ExecutionResponse;
import com.palm.api.responses.TransferResponse;
import com.palm.domain.AuditService;
import com.palm.domain.TransferEligibilityFacade;
import com.palm.domain.TransferService;
import com.palm.domain.model.ExecutionOutcome;
import com.palm.domain.model.TransferStatus;
import com.palm.domain.model.request.ApprovalRequest;
import com.palm.domain.model.request.TransferCreateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/transfers")
@RequiredArgsConstructor
@Tag(name = "2. Transfers", description = "Create requests, check eligibility, simulate execution")
public class TransferController {

    private final TransferService transferService;
    private final TransferEligibilityFacade eligibilityFacade;
    private final AuditService auditService;

    @Operation(summary = "Create a transfer request (DRAFT)",
            description = "Only the format is validated here. Business problems (balance, statuses, ...) are explained by the eligibility check.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "DRAFT request created"),
            @ApiResponse(responseCode = "400", description = "Invalid payload (missing fields, more than 15+4 digits)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransferResponse create(@Valid @RequestBody TransferCreateRequest request) {
        return TransferResponse.from(transferService.createTransfer(request));
    }

    @Operation(summary = "Transfer history (newest first)")
    @GetMapping
    public List<TransferResponse> history(@RequestParam(name = "status", required = false) TransferStatus status) {
        return transferService.getHistory(status).stream().map(TransferResponse::from).toList();
    }

    @Operation(summary = "Get a transfer with its last eligibility result and audit history")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Found"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}")
    public TransferResponse get(@PathVariable("id") Long id) {
        var transfer = transferService.getTransfer(id);
        var history = auditService.getEvents(id).stream().map(AuditEventResponse::from).toList();
        return TransferResponse.from(transfer, history);
    }

    @Operation(summary = "Run the eligibility check (Facade)",
            description = "Returns ELIGIBLE or INELIGIBLE with all reasons, checked rules and check time. "
                    + "The request moves to ELIGIBLE/INELIGIBLE; it can be re-checked until it is COMPLETED.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Check performed (see decision)"),
            @ApiResponse(responseCode = "404", description = "Transfer not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Transfer already COMPLETED",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/{id}/eligibility")
    public EligibilityResponse checkEligibility(@PathVariable("id") Long id) {
        return EligibilityResponse.from(eligibilityFacade.checkEligibility(id));
    }

    @Operation(summary = "Four-eyes approval of a large transfer",
            description = "Needed when the eligibility result carries the APPROVAL_REQUIRED condition "
                    + "(cash from 3000, securities from 100 units). The approver must differ from createdBy.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Approved"),
            @ApiResponse(responseCode = "404", description = "Transfer not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Approval not applicable, already approved, or approver = creator",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/{id}/approve")
    public TransferResponse approve(@PathVariable("id") Long id, @Valid @RequestBody ApprovalRequest request) {
        return TransferResponse.from(eligibilityFacade.approve(id, request.approvedBy()));
    }

    @Operation(summary = "Simulate execution of an ELIGIBLE transfer",
            description = """
                    Re-validates balances under lock and atomically updates both training positions and the status.
                    Idempotency: an executed transfer is never executed again. Repeating the call with the same
                    `Idempotency-Key` returns the stored outcome (200, replayed=true); any other repeat returns 409.
                    If re-validation fails the transfer becomes INELIGIBLE, nothing is moved and 409 is returned
                    with the reasons in the body.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Executed (or idempotent replay)"),
            @ApiResponse(responseCode = "404", description = "Transfer not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Not ELIGIBLE, approval missing, already executed, re-validation failed or concurrent modification")
    })
    @PostMapping("/{id}/execute")
    public ResponseEntity<ExecutionResponse> execute(
            @PathVariable("id") Long id,
            @Parameter(description = "Optional client key that makes retries safe")
            @RequestHeader(name = "Idempotency-Key", required = false) @Size(max = 64) String idempotencyKey) {
        ExecutionOutcome outcome = eligibilityFacade.execute(id, idempotencyKey);
        HttpStatus status = outcome.executed() ? HttpStatus.OK : HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(ExecutionResponse.from(outcome));
    }
}
