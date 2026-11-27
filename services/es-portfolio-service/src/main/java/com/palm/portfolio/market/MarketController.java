package com.palm.portfolio.market;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Market data", description = "Quotes, trading sessions, daily bars and the end-of-day close")
@RestController
@RequestMapping("/api/portfolio/market")
@RequiredArgsConstructor
public class MarketController {

    private final MarketDataService market;

    @GetMapping("/quotes/{code}")
    public QuoteResponse quote(@PathVariable String code) {
        return market.quote(code);
    }

    @Operation(summary = "Quotes for ?codes=AAPL,MSFT (all assets when omitted)")
    @GetMapping("/quotes")
    public List<QuoteResponse> quotes(@RequestParam(required = false) String codes) {
        return market.quotes(codes);
    }

    @Operation(summary = "Daily bars, default the last 30 days")
    @GetMapping("/bars/{code}")
    public List<BarDto> bars(@PathVariable String code,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return market.bars(code, from, to);
    }

    @Operation(summary = "Bulk upsert of daily bars (seeding); latest bar becomes eodClose, the one before previousClose")
    @PutMapping("/bars/{code}")
    public QuoteResponse upsertBars(@PathVariable String code, @RequestBody @NotEmpty List<@Valid BarDto> bars) {
        return market.upsertBars(code, bars);
    }

    @Operation(summary = "End-of-day close: eodClose := lastPrice, day bar written, market.eod.published sent")
    @PostMapping("/eod/close")
    public EodPublished closeDay() {
        return market.closeDay();
    }
}
