-- Demo name for party 1 (was Client-A), at the user's request for the presentation.
-- Contact details, tax id and bank numbers stay obviously fake (example.test, 555 numbers).
UPDATE party SET alias = 'Valentina Astafi' WHERE id = 1;
UPDATE party_profile SET given_name = 'Valentina', family_name = 'Astafi' WHERE party_id = 1;
UPDATE bank_relationship SET account_owner_name = 'Valentina Astafi' WHERE account_owner_name = 'Anna Client-A';
