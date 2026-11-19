-- Educational, fictional data only. No real people, accounts or securities.
INSERT INTO asset (code, type, name, currency, quantity_scale)
VALUES ('USD', 'CASH', 'US dollar (training)', 'USD', 2),
       ('EUR', 'CASH', 'Euro (training)', 'EUR', 2),
       ('MDL', 'CASH', 'Moldovan leu (training)', 'MDL', 2),
       ('EDU-ACME', 'SECURITY', 'Acme Learning Corp. ordinary share (fictional)', 'USD', 0),
       ('EDU-BOND', 'SECURITY', 'Training Treasury bond 2030 (fictional)', 'USD', 0);

INSERT INTO account (account_num, owner_alias, account_type, status, settlement_currency)
VALUES ('MD100001A', 'Client-A', 'CURRENT', 'ACTIVE', 'USD'),
       ('MD100002B', 'Client-B', 'CURRENT', 'ACTIVE', 'USD'),
       ('MD100003C', 'Client-C', 'BROKERAGE', 'ACTIVE', 'USD'),
       ('MD100004D', 'Client-D', 'BROKERAGE', 'ACTIVE', 'USD'),
       ('MD100005E', 'Client-E', 'CURRENT', 'ACTIVE', 'EUR'),
       ('MD100006F', 'Client-F', 'CURRENT', 'CLOSED', 'USD'),
       ('MD100007G', 'Client-G', 'CUSTODY', 'ACTIVE', 'USD');

INSERT INTO account_position (account_id, asset_code, quantity)
SELECT a.id, p.asset_code, p.quantity
FROM account a
         JOIN (VALUES ('MD100001A', 'USD', 700.00),
                      ('MD100002B', 'USD', 150.00),
                      ('MD100003C', 'USD', 5000.00),
                      ('MD100003C', 'EDU-ACME', 120),
                      ('MD100003C', 'EDU-BOND', 10),
                      ('MD100004D', 'EDU-ACME', 5),
                      ('MD100005E', 'EUR', 900.00),
                      ('MD100006F', 'USD', 50.00)) AS p (account_num, asset_code, quantity)
              ON a.account_num = p.account_num;

INSERT INTO transfer_template (name, from_account_id, to_account_id, asset_code, quantity)
SELECT 'Monthly USD payout (training)', id, NULL, 'USD', 250.00
FROM account
WHERE account_num = 'MD100003C';

INSERT INTO template_instruction (template_id, idx, instruction)
SELECT t.id, 0, 'Educational payout - no real money is moved'
FROM transfer_template t
WHERE t.name = 'Monthly USD payout (training)';

INSERT INTO template_instruction (template_id, idx, instruction)
SELECT t.id, 1, 'Reference: TPL-USD-MONTHLY'
FROM transfer_template t
WHERE t.name = 'Monthly USD payout (training)';
