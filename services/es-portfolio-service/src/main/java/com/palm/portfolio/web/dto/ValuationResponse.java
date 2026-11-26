package com.palm.portfolio.web.dto;

import com.palm.portfolio.service.PriceBasis;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ValuationResponse(Long accountId, PriceBasis priceBasis, List<PositionResponse> positions,
                                Map<String, BigDecimal> totalsByCurrency, Instant valuedAt) {
}
