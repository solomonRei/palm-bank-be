package com.palm.portfolio.web;

import com.palm.portfolio.service.PositionService;
import com.palm.portfolio.service.PriceBasis;
import org.springframework.web.bind.annotation.RequestParam;
import com.palm.portfolio.web.dto.PositionQuantityRequest;
import com.palm.portfolio.web.dto.PositionResponse;
import com.palm.portfolio.web.dto.ValuationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Positions", description = "Holdings and valuation by IAM account id")
@RestController
@RequestMapping("/api/portfolio/accounts/{accountId}")
@RequiredArgsConstructor
public class PositionController {

    private final PositionService positionService;

    @Operation(summary = "Positions of an account (empty list if none)")
    @GetMapping("/positions")
    public List<PositionResponse> positions(@PathVariable Long accountId) {
        return positionService.positions(accountId);
    }

    @Operation(summary = "Set a position quantity (administration / seeding)")
    @PutMapping("/positions/{assetCode}")
    public PositionResponse setPosition(@PathVariable Long accountId, @PathVariable String assetCode,
                                        @Valid @RequestBody PositionQuantityRequest request) {
        return positionService.setQuantity(accountId, assetCode, request.quantity());
    }

    @Operation(summary = "Market value of the account, totals per currency; priceBasis EOD (default) or LAST")
    @GetMapping("/valuation")
    public ValuationResponse valuation(@PathVariable Long accountId,
                                       @RequestParam(defaultValue = "EOD") PriceBasis priceBasis) {
        return positionService.valuation(accountId, priceBasis);
    }
}
