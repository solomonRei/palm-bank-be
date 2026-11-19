-- Business rules v2: asset suspension, four-eyes approval, indexes for history-based rules.
ALTER TABLE asset ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE';

ALTER TABLE transfer_request ADD COLUMN created_by VARCHAR(64) NOT NULL DEFAULT 'operator';
ALTER TABLE transfer_request ADD COLUMN approval_required BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE transfer_request ADD COLUMN approved_by VARCHAR(64);
ALTER TABLE transfer_request ADD COLUMN approved_at TIMESTAMP WITH TIME ZONE;

-- daily limit and duplicate detection look up executed outgoing transfers of an account
CREATE INDEX idx_transfer_outgoing ON transfer_request (from_account_id, asset_code, status, executed_at);

-- Training data for the new rules (fictional)
INSERT INTO asset (code, type, name, currency, quantity_scale, status)
VALUES ('EDU-HALT', 'SECURITY', 'Halted Training Industries share (fictional, suspended)', 'USD', 0, 'SUSPENDED');

INSERT INTO account (account_num, owner_alias, account_type, status, settlement_currency)
VALUES ('MD100008H', 'Client-H', 'BROKERAGE', 'FROZEN', 'USD');

INSERT INTO account_position (account_id, asset_code, quantity)
SELECT a.id, p.asset_code, p.quantity
FROM account a
         JOIN (VALUES ('MD100003C', 'EDU-HALT', 5),
                      ('MD100008H', 'USD', 1000.00)) AS p (account_num, asset_code, quantity)
              ON a.account_num = p.account_num;
