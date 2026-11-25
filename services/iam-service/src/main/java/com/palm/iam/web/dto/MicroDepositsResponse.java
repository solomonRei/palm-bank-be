package com.palm.iam.web.dto;

import java.math.BigDecimal;
import java.util.List;

public record MicroDepositsResponse(List<BigDecimal> amounts) {
}
