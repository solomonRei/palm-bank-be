-- Educational data. Account ids match the IAM service (1..14).
INSERT INTO asset (code, type, name, currency, quantity_scale, status, last_price, price_as_of)
VALUES ('USD', 'CASH', 'US Dollar', 'USD', 2, 'ACTIVE', 1, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00'),
       ('EUR', 'CASH', 'Euro', 'EUR', 2, 'ACTIVE', 1, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00'),
       ('MDL', 'CASH', 'Moldovan Leu', 'MDL', 2, 'ACTIVE', 1, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00'),
       ('EDU-ACME', 'SECURITY', 'Edu Acme Corp. (fictional share)', 'USD', 0, 'ACTIVE', 125.50, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00'),
       ('EDU-BOND', 'SECURITY', 'Edu Government Bond (fictional)', 'USD', 0, 'ACTIVE', 98.20, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00'),
       ('EDU-HALT', 'SECURITY', 'Edu Halted Inc. (trading suspended)', 'USD', 0, 'SUSPENDED', 12.00, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00'),
       ('EDU-LOCK', 'SECURITY', 'Edu Locked Ltd. (Rule 144 restricted)', 'USD', 0, 'RESTRICTED', 40.00, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00');

INSERT INTO account_position (account_id, asset_code, quantity)
VALUES (1, 'USD', 7000),
       (2, 'USD', 300),
       (3, 'USD', 20000),
       (3, 'EDU-ACME', 150),
       (4, 'USD', 40000),
       (4, 'EDU-ACME', 50),
       (5, 'USD', 6000),
       (5, 'EDU-BOND', 20),
       (6, 'USD', 12000),
       (6, 'EDU-ACME', 30),
       (7, 'USD', 9000),
       (8, 'USD', 1000),
       (9, 'USD', 4000),
       (10, 'EDU-BOND', 500),
       (10, 'EDU-LOCK', 100),
       (11, 'USD', 2500),
       (12, 'USD', 3000),
       (13, 'USD', 15000),
       (14, 'USD', 100000);
