package com.palm.domain.model.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Parameters changed on the template copy before the new transfer request is created. */
public record TemplateCopyRequest(
        @NotNull Long toAccountId,
        @Digits(integer = 15, fraction = 4) BigDecimal quantity,
        @Size(max = 255) String additionalInstruction) {
}
