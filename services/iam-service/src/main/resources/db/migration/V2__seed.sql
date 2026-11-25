-- Educational data. Aliases are fictional; account ids 1-14 match the EsPortfolio seed.
INSERT INTO party (id, alias, party_type, date_of_birth, kyc_status)
VALUES (1, 'Client-A', 'PERSON', DATE '1985-03-10', 'VERIFIED'),
       (2, 'Client-B', 'PERSON', DATE '1990-11-20', 'VERIFIED'),
       (3, 'Client-C', 'PERSON', DATE '1962-07-01', 'VERIFIED'),
       (4, 'Client-D', 'PERSON', DATE '2001-02-14', 'VERIFIED'),
       (5, 'Client-E', 'PERSON', DATE '1995-05-05', 'PENDING'),
       (6, 'Minor-F', 'PERSON', DATE '2014-09-09', 'VERIFIED'),
       (7, 'Edu-Trust', 'ENTITY', NULL, 'VERIFIED'),
       (8, 'Edu-Corp', 'ENTITY', NULL, 'VERIFIED');

INSERT INTO account (id, account_num, account_type, registration_type, status, settlement_currency, opened_at)
VALUES (1, 'MD100001A', 'CURRENT', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2020-01-10'),
       (2, 'MD100002B', 'CURRENT', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2020-02-11'),
       (3, 'MD100003C', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2021-03-12'),
       (4, 'MD100004D', 'BROKERAGE', 'IRA_TRADITIONAL', 'ACTIVE', 'USD', DATE '2018-04-02'),
       (5, 'MD100005E', 'BROKERAGE', 'IRA_ROTH', 'ACTIVE', 'USD', DATE '2022-05-03'),
       (6, 'MD100006F', 'BROKERAGE', 'JOINT', 'ACTIVE', 'USD', DATE '2019-06-04'),
       (7, 'MD100007G', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2023-07-05'),
       (8, 'MD100008H', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2026-08-06'),
       (9, 'MD100009I', 'BROKERAGE', 'CUSTODIAL_UTMA', 'ACTIVE', 'USD', DATE '2024-09-07'),
       (10, 'MD100010J', 'CUSTODY', 'TRUST', 'ACTIVE', 'USD', DATE '2017-10-08'),
       (11, 'MD100011K', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2021-11-09'),
       (12, 'MD100012L', 'BROKERAGE', 'IRA_SIMPLE', 'ACTIVE', 'USD', DATE '2025-06-01'),
       (13, 'MD100013M', 'BROKERAGE', 'IRA_INHERITED', 'ACTIVE', 'USD', DATE '2024-01-15'),
       (14, 'MD100014N', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2016-12-01');

INSERT INTO account_owner (account_id, party_id, role)
VALUES (1, 1, 'PRIMARY'),
       (2, 2, 'PRIMARY'),
       (3, 1, 'PRIMARY'),
       (4, 3, 'PRIMARY'),
       (5, 4, 'PRIMARY'),
       (6, 1, 'PRIMARY'),
       (6, 2, 'JOINT'),
       (7, 4, 'PRIMARY'),
       (8, 5, 'PRIMARY'),
       (9, 2, 'CUSTODIAN'),
       (9, 6, 'MINOR'),
       (10, 7, 'PRIMARY'),
       (10, 3, 'TRUSTEE'),
       (11, 2, 'PRIMARY'),
       (12, 4, 'PRIMARY'),
       (13, 3, 'PRIMARY'),
       (14, 3, 'PRIMARY');

INSERT INTO account_restriction (account_id, code, reason, since)
VALUES (11, 'AML_HOLD', 'Unusual activity under review (educational)', TIMESTAMP WITH TIME ZONE '2026-11-01 00:00:00+00');

INSERT INTO transfer_authorization (id, account_id, type, payee_account_id, asset_code, max_amount, valid_from,
                                    valid_until, status, signed_by_all_owners, medallion_guaranteed, created_at)
VALUES (1, 1, 'SLOA', 2, 'USD', 1000, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00',
        TIMESTAMP WITH TIME ZONE '2027-12-31 23:59:59+00', 'ACTIVE', TRUE, FALSE, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00'),
       (2, 3, 'LOA', 2, NULL, 50000, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00',
        TIMESTAMP WITH TIME ZONE '2027-12-31 23:59:59+00', 'ACTIVE', TRUE, FALSE, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00'),
       (3, 4, 'IRA_DISTRIBUTION_FORM', NULL, NULL, NULL, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00',
        NULL, 'ACTIVE', TRUE, FALSE, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00'),
       (4, 6, 'LOA', 2, NULL, 5000, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00',
        TIMESTAMP WITH TIME ZONE '2027-12-31 23:59:59+00', 'ACTIVE', FALSE, FALSE, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00'),
       (5, 5, 'IRA_DISTRIBUTION_FORM', NULL, NULL, NULL, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00',
        NULL, 'ACTIVE', TRUE, FALSE, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00'),
       (6, 3, 'LOA', 14, NULL, NULL, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00',
        TIMESTAMP WITH TIME ZONE '2027-12-31 23:59:59+00', 'ACTIVE', TRUE, TRUE, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00');

INSERT INTO app_user (username, display_name, active)
VALUES ('op-anna', 'Anna (operator)', TRUE),
       ('op-boris', 'Boris (senior operator)', TRUE),
       ('supervisor', 'Supervisor', TRUE),
       ('intern', 'Intern (inactive)', FALSE);

INSERT INTO app_user_role (username, role)
VALUES ('op-anna', 'OPERATOR'),
       ('op-boris', 'OPERATOR'),
       ('op-boris', 'APPROVER'),
       ('supervisor', 'APPROVER'),
       ('supervisor', 'ADMIN');

-- Identity columns continue after the explicit seed ids (works on H2 and PostgreSQL).
ALTER TABLE party ALTER COLUMN id RESTART WITH 100;
ALTER TABLE account ALTER COLUMN id RESTART WITH 100;
ALTER TABLE account_owner ALTER COLUMN id RESTART WITH 100;
ALTER TABLE account_restriction ALTER COLUMN id RESTART WITH 100;
ALTER TABLE transfer_authorization ALTER COLUMN id RESTART WITH 100;
