package com.palm.domain.model;

import java.math.BigDecimal;

public record SettlementReceipt(String processor,
                                String note,
                                BigDecimal senderBalanceAfter,
                                BigDecimal receiverBalanceAfter) {
}
