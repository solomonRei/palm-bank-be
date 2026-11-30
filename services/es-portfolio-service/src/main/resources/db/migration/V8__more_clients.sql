-- Holdings of the four accounts added in IAM V7 (15-18).
INSERT INTO account_position (account_id, asset_code, quantity)
SELECT p.account_id, p.asset_code, p.quantity
FROM (VALUES
    -- 15 Natalia Burlacu brokerage: tech growth
    (15, 'USD', 12500), (15, 'AAPL', 25), (15, 'MSFT', 12), (15, 'NVDA', 18), (15, 'GOOGL', 10), (15, 'QQQ', 8),
    -- 16 Elena Cojuhari brokerage: income
    (16, 'USD', 8400), (16, 'JNJ', 30), (16, 'PG', 25), (16, 'KO', 60), (16, 'BND', 150), (16, 'VOO', 12),
    -- 17 E. Bitca brokerage: diversified
    (17, 'USD', 5300), (17, 'SPY', 9), (17, 'AMZN', 14), (17, 'JPM', 20), (17, 'V', 10), (17, 'GLD', 6),
    -- 18 C. Fistic current account: cash only
    (18, 'USD', 3750)
     ) AS p(account_id, asset_code, quantity)
WHERE EXISTS (SELECT 1 FROM asset a WHERE a.code = p.asset_code)
  AND NOT EXISTS (SELECT 1 FROM account_position x WHERE x.account_id = p.account_id AND x.asset_code = p.asset_code);
