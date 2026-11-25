-- Roles HO (Home Office) / FA (Financial Advisor, reports to an HO) / CLIENT replace OPERATOR / APPROVER / ADMIN.
-- Advisors service accounts; client users are linked to a party. Documents get the ADA review lifecycle.

ALTER TABLE app_user ADD COLUMN supervisor VARCHAR(64);
ALTER TABLE app_user ADD COLUMN party_id BIGINT;
ALTER TABLE account ADD COLUMN advisor VARCHAR(64);

ALTER TABLE transfer_authorization ADD COLUMN uploaded_by VARCHAR(64);
ALTER TABLE transfer_authorization ADD COLUMN reviewed_by VARCHAR(64);
ALTER TABLE transfer_authorization ADD COLUMN reviewed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE transfer_authorization ADD COLUMN review_note VARCHAR(500);

-- Documents already on file were accepted before ADA existed: treat them as approved.
UPDATE transfer_authorization SET status = 'ADA_APPROVED', reviewed_by = 'ho-helen', reviewed_at = created_at
WHERE status = 'ACTIVE';
UPDATE transfer_authorization SET reviewed_by = 'ho-helen', reviewed_at = created_at WHERE status = 'USED';

-- Users (fictional)
DELETE FROM app_user_role;
DELETE FROM app_user;

INSERT INTO app_user (username, display_name, active, supervisor, party_id)
VALUES ('ho-helen', 'Helen Moraru (Home Office)', TRUE, NULL, NULL),
       ('ho-victor', 'Victor Lungu (Home Office)', TRUE, NULL, NULL),
       ('fa-anna', 'Anna Rusu (Advisor)', TRUE, 'ho-helen', NULL),
       ('fa-boris', 'Boris Ceban (Advisor)', TRUE, 'ho-victor', NULL),
       ('fa-intern', 'Intern Advisor (inactive)', FALSE, 'ho-helen', NULL),
       ('client-a', 'Client A', TRUE, NULL, 1),
       ('client-b', 'Client B', TRUE, NULL, 2),
       ('client-c', 'Client C', TRUE, NULL, 3),
       ('client-d', 'Client D', TRUE, NULL, 4);

INSERT INTO app_user_role (username, role)
VALUES ('ho-helen', 'HO'),
       ('ho-victor', 'HO'),
       ('fa-anna', 'FA'),
       ('fa-boris', 'FA'),
       ('fa-intern', 'FA'),
       ('client-a', 'CLIENT'),
       ('client-b', 'CLIENT'),
       ('client-c', 'CLIENT'),
       ('client-d', 'CLIENT');

-- fa-anna services Client A / Client B households, fa-boris everything else
UPDATE account SET advisor = 'fa-anna' WHERE id IN (1, 2, 3, 6, 9);
UPDATE account SET advisor = 'fa-boris' WHERE advisor IS NULL;

-- Two documents waiting for / failing ADA review, to show the lifecycle
INSERT INTO transfer_authorization (account_id, type, payee_account_id, asset_code, max_amount, valid_from, valid_until,
                                    status, signed_by_all_owners, medallion_guaranteed, created_at, uploaded_by)
VALUES (7, 'SLOA', 3, NULL, 20000, TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+00',
        TIMESTAMP WITH TIME ZONE '2028-12-31 23:59:59+00', 'ADA_PENDING', TRUE, FALSE,
        TIMESTAMP WITH TIME ZONE '2026-11-20 09:00:00+00', 'fa-boris');
INSERT INTO transfer_authorization (account_id, type, payee_account_id, asset_code, max_amount, valid_from, valid_until,
                                    status, signed_by_all_owners, medallion_guaranteed, created_at, uploaded_by,
                                    reviewed_by, reviewed_at, review_note)
VALUES (5, 'IRA_DISTRIBUTION_FORM', NULL, NULL, NULL, TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+00', NULL,
        'ADA_REJECTED', TRUE, FALSE, TIMESTAMP WITH TIME ZONE '2026-11-18 10:00:00+00', 'client-d',
        'ho-victor', TIMESTAMP WITH TIME ZONE '2026-11-19 15:30:00+00', 'Withholding election is not signed');
