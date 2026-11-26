package com.palm.portfolio.web;

import com.palm.portfolio.service.SettlementFacade;
import com.palm.portfolio.service.SettlementService;
import com.palm.portfolio.web.dto.SettlementReceipt;
import com.palm.portfolio.web.dto.SettlementRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@Tag(name = "Settlements", description = "Atomic, idempotent movement of an asset between two accounts")
@RestController
@RequestMapping("/api/portfolio/settlements")
@RequiredArgsConstructor
public class SettlementController {

    private final SettlementFacade settlementFacade;
    private final SettlementService settlementService;

    @Operation(summary = "Settle a transfer: 201 new, 200 replay of the same transferRef, 409 on conflict")
    @PostMapping
    public ResponseEntity<SettlementReceipt> settle(@Valid @RequestBody SettlementRequest request) {
        SettlementReceipt receipt = settlementFacade.settle(request);
        return ResponseEntity.status(receipt.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(receipt);
    }

    @GetMapping("/{transferRef}")
    public SettlementReceipt get(@PathVariable String transferRef) {
        return settlementService.get(transferRef);
    }

    @Operation(summary = "Movements where the account is sender or receiver")
    @GetMapping
    public List<SettlementReceipt> list(@RequestParam Long accountId,
                                        @RequestParam(required = false)
                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant since) {
        return settlementService.findByAccount(accountId, since);
    }
}
