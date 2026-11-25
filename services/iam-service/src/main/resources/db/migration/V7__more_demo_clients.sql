-- Demo names given by the user for the presentation. Contact details, tax ids and bank numbers stay fake.
UPDATE party SET alias = 'Viorel Bostan' WHERE id = 3;
UPDATE party SET alias = 'Elena Gogoi' WHERE id = 4;
UPDATE party SET alias = 'Mihail Gavrilița' WHERE id = 5;
UPDATE party_profile SET given_name = 'Viorel', family_name = 'Bostan' WHERE party_id = 3;
UPDATE party_profile SET given_name = 'Elena', family_name = 'Gogoi' WHERE party_id = 4;
UPDATE party_profile SET given_name = 'Mihail', family_name = 'Gavrilița' WHERE party_id = 5;
UPDATE bank_relationship SET account_owner_name = 'Viorel Bostan' WHERE account_owner_name = 'Clara Client-C';
UPDATE bank_relationship SET account_owner_name = 'Elena Gogoi' WHERE account_owner_name = 'Dmitri Client-D';
UPDATE bank_relationship SET account_owner_name = 'Mihail Gavrilița' WHERE account_owner_name = 'Elena Client-E';
UPDATE app_user SET display_name = 'Valentina Astafi' WHERE username = 'client-a';
UPDATE app_user SET display_name = 'Viorel Bostan' WHERE username = 'client-c';
UPDATE app_user SET display_name = 'Elena Gogoi' WHERE username = 'client-d';

-- Four more clients, one account each (ids 15-18 match the EsPortfolio seed).
INSERT INTO party (id, alias, party_type, date_of_birth, kyc_status)
VALUES (9, 'Natalia Burlacu', 'PERSON', DATE '1978-04-12', 'VERIFIED'),
       (10, 'Elena Cojuhari', 'PERSON', DATE '1980-09-23', 'VERIFIED'),
       (11, 'E. Bîtcă', 'PERSON', DATE '1983-01-30', 'VERIFIED'),
       (12, 'C. Fistic', 'PERSON', DATE '1987-06-18', 'VERIFIED');

INSERT INTO party_profile (party_id, given_name, family_name, email, phone, street, city, state, postal_code, country,
                           tax_id_type, tax_id_last4, citizenship, tax_residency, employment_status, risk_tolerance,
                           investment_objective, notification_channels, muted_alert_types, updated_at)
VALUES (9, 'Natalia', 'Burlacu', 'party9@example.test', '+1-555-0109', '9 Demo St', 'Austin', 'TX', '78709', 'USA',
        'SSN', '0109', 'USA', 'USA', 'EMPLOYED', 'MEDIUM', 'GROWTH', 'EMAIL', '', TIMESTAMP WITH TIME ZONE '2026-12-03 10:00:00+00'),
       (10, 'Elena', 'Cojuhari', 'party10@example.test', '+1-555-0110', '10 Demo St', 'Denver', 'CO', '80210', 'USA',
        'SSN', '0110', 'USA', 'USA', 'EMPLOYED', 'LOW', 'INCOME', 'EMAIL', '', TIMESTAMP WITH TIME ZONE '2026-12-03 10:00:00+00'),
       (11, 'E.', 'Bîtcă', 'party11@example.test', '+1-555-0111', '11 Demo St', 'Seattle', 'WA', '98111', 'USA',
        'SSN', '0111', 'USA', 'USA', 'EMPLOYED', 'HIGH', 'GROWTH', 'EMAIL,PUSH', '', TIMESTAMP WITH TIME ZONE '2026-12-03 10:00:00+00'),
       (12, 'C.', 'Fistic', 'party12@example.test', '+1-555-0112', '12 Demo St', 'Miami', 'FL', '33112', 'USA',
        'SSN', '0112', 'USA', 'USA', 'EMPLOYED', 'MEDIUM', 'GROWTH', 'EMAIL', '', TIMESTAMP WITH TIME ZONE '2026-12-03 10:00:00+00');

INSERT INTO account (id, account_num, account_type, registration_type, status, settlement_currency, opened_at, advisor)
VALUES (15, 'MD100015O', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2022-02-14', 'fa-anna'),
       (16, 'MD100016P', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2021-09-01', 'fa-anna'),
       (17, 'MD100017Q', 'BROKERAGE', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2023-03-20', 'fa-boris'),
       (18, 'MD100018R', 'CURRENT', 'INDIVIDUAL', 'ACTIVE', 'USD', DATE '2024-10-07', 'fa-boris');

INSERT INTO account_owner (account_id, party_id, role)
VALUES (15, 9, 'PRIMARY'),
       (16, 10, 'PRIMARY'),
       (17, 11, 'PRIMARY'),
       (18, 12, 'PRIMARY');

INSERT INTO account_configuration (account_id, updated_by, updated_at)
SELECT id, 'system', TIMESTAMP WITH TIME ZONE '2026-12-03 10:00:00+00' FROM account WHERE id BETWEEN 15 AND 18;
