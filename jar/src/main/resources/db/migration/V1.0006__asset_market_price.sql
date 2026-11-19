-- Informational market quote for an asset (filled by scripts/seed-stocks.sh).
ALTER TABLE asset ADD COLUMN last_price NUMERIC(19, 4);
ALTER TABLE asset ADD COLUMN price_as_of TIMESTAMP WITH TIME ZONE;
