package com.palm.portfolio.web;

import com.palm.portfolio.market.MarketSessionCalculator;
import com.palm.portfolio.service.AssetService;
import com.palm.portfolio.web.dto.AssetResponse;
import com.palm.portfolio.web.dto.AssetStatusRequest;
import com.palm.portfolio.web.dto.AssetUpsertRequest;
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

@Tag(name = "Assets", description = "Asset catalog with market quotes")
@RestController
@RequestMapping("/api/portfolio/assets")
@RequiredArgsConstructor
public class AssetController {

    private final AssetService assetService;
    private final MarketSessionCalculator sessions;

    @GetMapping
    public List<AssetResponse> list() {
        return assetService.findAll().stream().map(a -> AssetResponse.from(a, sessions.sessionOf(a))).toList();
    }

    @GetMapping("/{code}")
    public AssetResponse get(@PathVariable String code) {
        return view(assetService.get(code));
    }

    @Operation(summary = "Create or update an asset (used by the quote seed script)")
    @PutMapping("/{code}")
    public AssetResponse upsert(@PathVariable String code, @Valid @RequestBody AssetUpsertRequest request) {
        return view(assetService.upsert(code, request));
    }

    @PutMapping("/{code}/status")
    public AssetResponse changeStatus(@PathVariable String code, @Valid @RequestBody AssetStatusRequest request) {
        return view(assetService.changeStatus(code, request.status()));
    }

    private AssetResponse view(com.palm.portfolio.entity.AssetEntity asset) {
        return AssetResponse.from(asset, sessions.sessionOf(asset));
    }
}
