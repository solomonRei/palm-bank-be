package com.palm.portfolio.ledger;

import com.palm.portfolio.service.PortfolioException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Ledger", description = "Transactions executed from the order queue, cash and withdrawable balances")
@RestController
@RequestMapping("/api/portfolio")
@RequiredArgsConstructor
public class LedgerController {

    private final TransactionRepository transactions;
    private final CashService cashService;
    private final BusinessCalendar calendar;
    private final DemoClockService demoClock;

    /** Body of {@code PUT /demo-clock}: a preset, or a wall-clock time in {@code zone} (calendar zone by default). */
    public record DemoClockRequest(DemoClockService.Preset preset, java.time.LocalDateTime localDateTime, String zone) {
    }

    @Operation(summary = "Demo clock: the time EsPortfolio believes it is (shifted for demonstrations)")
    @GetMapping("/demo-clock")
    public DemoClockService.State demoClock() {
        return demoClock.state();
    }

    @Operation(summary = "Shift the demo clock to a preset (WEEKEND, AFTER_CUTOFF, HOLIDAY, BEFORE_CUTOFF, MIDDAY, "
            + "NEXT_OPEN, REAL) or to a wall-clock time; waiting orders settle once the shifted time reaches them")
    @org.springframework.web.bind.annotation.PutMapping("/demo-clock")
    public DemoClockService.State setDemoClock(@org.springframework.web.bind.annotation.RequestBody DemoClockRequest body) {
        if (body.localDateTime() != null) {
            return demoClock.setLocal(body.localDateTime(), body.zone());
        }
        return demoClock.apply(body.preset() == null ? DemoClockService.Preset.REAL : body.preset());
    }

    @Operation(summary = "Back to real time")
    @org.springframework.web.bind.annotation.DeleteMapping("/demo-clock")
    public DemoClockService.State resetDemoClock() {
        return demoClock.reset();
    }

    @Operation(summary = "Business window for money movement: open now?, next opening, cutoff (EOD)")
    @GetMapping("/business-window")
    public BusinessCalendar.Window businessWindow() {
        return calendar.window();
    }

    @Operation(summary = "Cash per currency: cash, withdrawable, pending ACH and deposit holds")
    @GetMapping("/accounts/{accountId}/cash")
    public List<CashBalanceResponse> cash(@PathVariable Long accountId) {
        return cashService.balances(accountId);
    }

    @Operation(summary = "Transactions, newest first; accountId matches either side")
    @GetMapping("/transactions")
    @Transactional(readOnly = true)
    public List<TransactionResponse> search(@RequestParam(required = false) Long accountId,
                                            @RequestParam(required = false) TransactionStatus status) {
        return transactions.search(accountId, status).stream().map(TransactionResponse::from).toList();
    }

    @GetMapping("/transactions/{id}")
    @Transactional(readOnly = true)
    public TransactionResponse get(@PathVariable Long id) {
        return transactions.findById(id).map(TransactionResponse::from)
                .orElseThrow(() -> notFound("Transaction " + id + " not found"));
    }

    @GetMapping("/transactions/by-order/{orderRef}")
    @Transactional(readOnly = true)
    public TransactionResponse byOrder(@PathVariable String orderRef) {
        return transactions.findByOrderRef(orderRef).map(TransactionResponse::from)
                .orElseThrow(() -> notFound("No transaction for order " + orderRef));
    }

    private static PortfolioException notFound(String message) {
        return new PortfolioException(HttpStatus.NOT_FOUND, "TRANSACTION_NOT_FOUND", message);
    }
}
