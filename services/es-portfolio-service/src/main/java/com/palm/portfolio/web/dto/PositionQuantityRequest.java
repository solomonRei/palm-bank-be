package com.palm.portfolio.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record PositionQuantityRequest(@NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal quantity) {
}
