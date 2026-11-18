package com.palm.service.workflow;

import com.palm.domain.model.SettlementReceipt;

/** Product of the Factory Method: settles (simulates) one kind of transfer. */
public interface TransferProcessor {

    SettlementReceipt settle(SettlementContext ctx);

    String name();
}
