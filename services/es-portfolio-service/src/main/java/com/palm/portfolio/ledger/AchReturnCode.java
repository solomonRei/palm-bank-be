package com.palm.portfolio.ledger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Optional;

/**
 * NACHA return codes, simulated like bank sandboxes do: the cents of the amount pick the outcome
 * ({@code 100.01} → R01). Any other amount clears normally.
 */
public enum AchReturnCode {
    R01(1, "Insufficient Funds"),
    R02(2, "Account Closed"),
    R03(3, "No Account / Unable to Locate Account"),
    R04(4, "Invalid Account Number"),
    R10(10, "Customer Advises Not Authorized");

    private final int magicCents;
    private final String description;

    AchReturnCode(int magicCents, String description) {
        this.magicCents = magicCents;
        this.description = description;
    }

    public String description() {
        return description;
    }

    public static Optional<AchReturnCode> forAmount(BigDecimal amount) {
        int cents = amount.setScale(2, RoundingMode.DOWN).remainder(BigDecimal.ONE).movePointRight(2).intValue();
        return Arrays.stream(values()).filter(c -> c.magicCents == cents).findFirst();
    }
}
