-- When EsPortfolio expects the money to move (journal processing time, ACH clearing, next business window).
ALTER TABLE transfer_order ADD COLUMN expected_settlement_at TIMESTAMP WITH TIME ZONE;
