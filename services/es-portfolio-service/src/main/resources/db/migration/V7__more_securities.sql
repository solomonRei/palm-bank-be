-- More securities for the demo: large caps from several sectors plus ETFs, with placeholder prices
-- (scripts/seed-stocks.sh refreshes them from a live quote feed), 22 daily bars each and positions on
-- the accounts that can hold securities. CURRENT accounts 1 and 2 stay cash-only on purpose; account 3
-- keeps its seed holdings (the API tests rely on them).
-- Everything is idempotent: assets and positions that already exist are kept.

INSERT INTO asset (code, type, name, currency, quantity_scale, status, last_price, price_as_of,
                   previous_close, eod_close, eod_date, last_trade_at, exchange)
SELECT v.code, 'SECURITY', v.name, 'USD', 0, 'ACTIVE', v.price, TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00',
       v.prev, v.price, DATE '2026-12-01', TIMESTAMP WITH TIME ZONE '2026-12-01 21:00:00+00', v.exchange
FROM (VALUES
          -- names the quote seeder adds on a live stack; listed so a fresh database has them too
          ('AMZN',  'Amazon.com Inc.',                 258.00, 255.40, 'NASDAQ'),
          ('META',  'Meta Platforms Inc. Class A',     632.00, 628.30, 'NASDAQ'),
          ('JPM',   'JPMorgan Chase & Co.',            320.00, 317.60, 'NYSE'),
          ('KO',    'The Coca-Cola Co.',                94.70,  94.95, 'NYSE'),
          -- technology / communication
          ('GOOGL', 'Alphabet Inc. Class A',           290.00, 287.10, 'NASDAQ'),
          ('TSLA',  'Tesla Inc.',                      425.00, 431.80, 'NASDAQ'),
          ('NFLX',  'Netflix Inc.',                    112.40, 110.90, 'NASDAQ'),
          ('AMD',   'Advanced Micro Devices Inc.',     215.30, 219.75, 'NASDAQ'),
          ('INTC',  'Intel Corp.',                      38.60,  38.15, 'NASDAQ'),
          ('ORCL',  'Oracle Corp.',                    201.25, 198.40, 'NYSE'),
          ('CRM',   'Salesforce Inc.',                 248.90, 251.30, 'NYSE'),
          ('ADBE',  'Adobe Inc.',                      342.15, 339.00, 'NASDAQ'),
          ('CSCO',  'Cisco Systems Inc.',               76.80,  76.20, 'NASDAQ'),
          ('DIS',   'The Walt Disney Co.',             108.70, 109.95, 'NYSE'),
          -- financials
          ('V',     'Visa Inc. Class A',               429.00, 425.60, 'NYSE'),
          ('MA',    'Mastercard Inc. Class A',         561.20, 556.80, 'NYSE'),
          ('BAC',   'Bank of America Corp.',            52.35,  52.80, 'NYSE'),
          ('GS',    'The Goldman Sachs Group Inc.',    805.40, 798.10, 'NYSE'),
          ('BRK.B', 'Berkshire Hathaway Inc. Class B', 498.60, 497.20, 'NYSE'),
          -- consumer / health / energy
          ('WMT',   'Walmart Inc.',                    104.90, 103.75, 'NYSE'),
          ('COST',  'Costco Wholesale Corp.',          912.30, 918.60, 'NASDAQ'),
          ('PEP',   'PepsiCo Inc.',                    146.20, 145.10, 'NASDAQ'),
          ('PG',    'Procter & Gamble Co.',            149.80, 150.40, 'NYSE'),
          ('JNJ',   'Johnson & Johnson',               203.10, 201.90, 'NYSE'),
          ('PFE',   'Pfizer Inc.',                      25.40,  25.65, 'NYSE'),
          ('XOM',   'Exxon Mobil Corp.',               117.30, 116.20, 'NYSE'),
          ('CVX',   'Chevron Corp.',                   153.70, 154.90, 'NYSE'),
          -- ETFs
          ('SPY',   'SPDR S&P 500 ETF Trust',          684.20, 680.50, 'NYSE ARCA'),
          ('QQQ',   'Invesco QQQ Trust',               622.80, 617.30, 'NASDAQ'),
          ('VTI',   'Vanguard Total Stock Market ETF', 336.40, 334.70, 'NYSE ARCA'),
          ('VOO',   'Vanguard S&P 500 ETF',            629.10, 625.80, 'NYSE ARCA'),
          ('BND',   'Vanguard Total Bond Market ETF',   74.20,  74.05, 'NASDAQ'),
          ('GLD',   'SPDR Gold Shares',                385.60, 381.90, 'NYSE ARCA'),
          ('VNQ',   'Vanguard Real Estate ETF',         90.15,  90.60, 'NYSE ARCA')
     ) AS v(code, name, price, prev, exchange)
WHERE NOT EXISTS (SELECT 1 FROM asset a WHERE a.code = v.code);

-- 22 weekday bars up to 2026-12-01 for every security that has none yet: a smooth deterministic
-- wiggle (±4 %) around the seed price that closes exactly at it on the last day, so charts and
-- EOD valuation have something to show. Plain SQL so it also runs on H2 in the tests.
INSERT INTO price_bar (asset_code, bar_date, open_price, high_price, low_price, close_price, adj_close, volume)
SELECT c.code, c.bar_day, round(c.px * 0.996, 4), round(c.px * 1.012, 4), round(c.px * 0.986, 4),
       round(c.px, 4), round(c.px, 4), 1000000 + mod(c.n * 37919 + ascii(c.code), 900000)
FROM (SELECT a.code, d.n, d.bar_day,
             a.last_price * (1 + CASE WHEN d.n = 0 THEN 0 ELSE CAST(0.04 * sin(d.n * 0.45 + length(a.code)) AS NUMERIC(19, 8)) END) AS px
      FROM asset a
      CROSS JOIN (VALUES
          (0, DATE '2026-12-01'), (1, DATE '2026-11-30'), (2, DATE '2026-11-27'), (3, DATE '2026-11-26'),
          (4, DATE '2026-11-25'), (5, DATE '2026-11-24'), (6, DATE '2026-11-23'), (7, DATE '2026-11-20'),
          (8, DATE '2026-11-19'), (9, DATE '2026-11-18'), (10, DATE '2026-11-17'), (11, DATE '2026-11-16'),
          (12, DATE '2026-11-13'), (13, DATE '2026-11-12'), (14, DATE '2026-11-11'), (15, DATE '2026-11-10'),
          (16, DATE '2026-11-09'), (17, DATE '2026-11-06'), (18, DATE '2026-11-05'), (19, DATE '2026-11-04'),
          (20, DATE '2026-11-03'), (21, DATE '2026-11-02')
      ) AS d(n, bar_day)
      WHERE a.type = 'SECURITY'
        AND a.last_price IS NOT NULL
        AND NOT EXISTS (SELECT 1 FROM price_bar b WHERE b.asset_code = a.code)) c;

INSERT INTO account_position (account_id, asset_code, quantity)
SELECT p.account_id, p.asset_code, p.quantity
FROM (VALUES
    -- 4 Client-C traditional IRA: income and index funds
    (4, 'VOO', 25), (4, 'BND', 200), (4, 'JNJ', 40), (4, 'PG', 35), (4, 'XOM', 50), (4, 'VNQ', 60),
    -- 5 Client-D Roth IRA: growth
    (5, 'QQQ', 15), (5, 'NVDA', 30), (5, 'MSFT', 12), (5, 'AMD', 20), (5, 'CRM', 10),
    -- 6 joint Client-A & Client-B
    (6, 'SPY', 10), (6, 'WMT', 45), (6, 'COST', 4), (6, 'DIS', 30), (6, 'BAC', 120),
    -- 7 Client-D brokerage: a diversified book
    (7, 'AAPL', 20), (7, 'MSFT', 15), (7, 'GOOGL', 18), (7, 'AMZN', 22), (7, 'JPM', 25), (7, 'V', 14),
    (7, 'MA', 8), (7, 'PEP', 30), (7, 'KO', 70), (7, 'CVX', 25), (7, 'GLD', 10), (7, 'EDU-ACME', 40),
    -- 8 Client-E brokerage (KYC pending)
    (8, 'SPY', 4), (8, 'INTC', 150), (8, 'PFE', 300), (8, 'CSCO', 60),
    -- 9 custodial UTMA for Minor-F
    (9, 'VTI', 30), (9, 'VOO', 10), (9, 'DIS', 15), (9, 'NFLX', 20),
    -- 10 trust custody
    (10, 'BRK.B', 40), (10, 'GS', 12), (10, 'SPY', 30), (10, 'BND', 400), (10, 'GLD', 25),
    -- 11 Client-B brokerage (AML hold) — holdings exist but cannot move
    (11, 'TSLA', 20), (11, 'META', 10), (11, 'ORCL', 25), (11, 'ADBE', 6),
    -- 12 Client-D SIMPLE IRA
    (12, 'VTI', 40), (12, 'BND', 120), (12, 'VNQ', 30),
    -- 13 Client-C inherited IRA
    (13, 'VOO', 18), (13, 'JNJ', 25), (13, 'PG', 20), (13, 'CVX', 30), (13, 'EDU-BOND', 60),
    -- 14 Client-C brokerage (Balanced model)
    (14, 'SPY', 20), (14, 'BND', 300), (14, 'MA', 10), (14, 'COST', 6), (14, 'BRK.B', 15)
     ) AS p(account_id, asset_code, quantity)
WHERE EXISTS (SELECT 1 FROM asset a WHERE a.code = p.asset_code)
  AND NOT EXISTS (SELECT 1 FROM account_position x WHERE x.account_id = p.account_id AND x.asset_code = p.asset_code);
