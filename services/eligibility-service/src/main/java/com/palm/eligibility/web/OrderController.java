package com.palm.eligibility.web;

import com.palm.domain.order.OrderStatus;
import com.palm.domain.order.OrderType;
import com.palm.eligibility.service.EligibilityView;
import com.palm.eligibility.service.OrderService;
import com.palm.eligibility.web.dto.Dtos.ApprovalRequest;
import com.palm.eligibility.web.dto.Dtos.CancelRequest;
import com.palm.eligibility.web.dto.Dtos.CreateAchTransferRequest;
import com.palm.eligibility.web.dto.Dtos.CreateTransferRequest;
import com.palm.eligibility.web.dto.Dtos.OrderView;
import com.palm.eligibility.web.dto.Dtos.SubmitResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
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

@Tag(name = "Orders", description = "Journals and ACH transfers: eligibility, approval, queue submission")
@Validated
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orders;

    @Operation(summary = "Create a DRAFT journal between two accounts (JOURNAL_CASH / JOURNAL_SECURITIES)")
    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderView createJournal(@Valid @RequestBody CreateTransferRequest request) {
        return orders.createJournal(request);
    }

    @Operation(summary = "Create a DRAFT ACH transfer with a linked bank account (INCOMING = deposit, OUTGOING = withdrawal)")
    @PostMapping("/ach-transfers")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderView createAch(@Valid @RequestBody CreateAchTransferRequest request) {
        return orders.createAch(request);
    }

    @GetMapping({"/orders", "/transfers"})
    public List<OrderView> list(@RequestParam(required = false) Long accountId,
                                @RequestParam(required = false) OrderStatus status,
                                @RequestParam(required = false) OrderType type) {
        return orders.list(accountId, status, type);
    }

    @Operation(summary = "Order with its status history and audit trail")
    @GetMapping({"/orders/{id}", "/transfers/{id}"})
    public OrderView get(@PathVariable Long id) {
        return orders.get(id);
    }

    @Operation(summary = "Run the eligibility check (journal chain or ACH chain) and store the decision")
    @PostMapping({"/orders/{id}/eligibility", "/transfers/{id}/eligibility"})
    public EligibilityView check(@PathVariable Long id) {
        return orders.check(id);
    }

    @Operation(summary = "Four-eyes approval by a Home Office (HO) user who did not take part in creating the order")
    @PostMapping({"/orders/{id}/approve", "/transfers/{id}/approve"})
    public OrderView approve(@PathVariable Long id, @Valid @RequestBody(required = false) ApprovalRequest request) {
        return orders.approve(id, request == null ? null : request.approvedBy());
    }

    @Operation(summary = "Home Office override of one DOCUMENT condition (e.g. LOA_REQUIRED); the order is re-checked")
    @PostMapping("/orders/{id}/document-overrides")
    public OrderView overrideDocument(@PathVariable Long id,
                                      @Valid @RequestBody com.palm.eligibility.web.dto.Dtos.DocumentOverrideRequest request) {
        return orders.overrideDocument(id, request.conditionCode(), request.reason(), request.grantedBy());
    }

    @Operation(summary = "Remove a document override; the order is re-checked")
    @DeleteMapping("/orders/{id}/document-overrides/{overrideId}")
    public OrderView revokeDocumentOverride(@PathVariable Long id, @PathVariable Long overrideId,
                                            @RequestParam(required = false) String revokedBy) {
        return orders.revokeDocumentOverride(id, overrideId, revokedBy);
    }

    @Operation(summary = "Submit to the execution queue: re-check, reserve LOA, QUEUED (202). Execution is asynchronous")
    @PostMapping({"/orders/{id}/submit", "/transfers/{id}/execute"})
    public ResponseEntity<SubmitResponse> submit(@PathVariable Long id,
                                                 @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String key) {
        SubmitResponse response = orders.submit(id, key.trim());
        return ResponseEntity.status(response.accepted() ? HttpStatus.ACCEPTED : HttpStatus.CONFLICT).body(response);
    }

    @Operation(summary = "Cancel an order that was not submitted yet")
    @PostMapping("/orders/{id}/cancel")
    public OrderView cancel(@PathVariable Long id, @Valid @RequestBody(required = false) CancelRequest request) {
        return orders.cancel(id, request == null ? null : request.canceledBy());
    }

    @Operation(summary = "Dry run of a journal: decide without storing")
    @PostMapping("/eligibility/check")
    public EligibilityView dryRun(@Valid @RequestBody CreateTransferRequest request) {
        return orders.dryRun(request);
    }

    @Operation(summary = "Dry run of an ACH transfer: decide without storing")
    @PostMapping("/ach-transfers/check")
    public EligibilityView dryRunAch(@Valid @RequestBody CreateAchTransferRequest request) {
        return orders.dryRunAch(request);
    }
}
