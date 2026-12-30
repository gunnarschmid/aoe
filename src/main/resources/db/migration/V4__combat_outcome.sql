-- What became of the planet in a combat (UC-022 BR-08), so that a conquest by the neutrals
-- and a revolution are no longer reported as "the planet stays with ...".
ALTER TABLE combat_report ADD COLUMN outcome VARCHAR(10) NOT NULL DEFAULT 'HELD';
UPDATE combat_report SET outcome = 'CONQUERED' WHERE new_owner_empire_id IS NOT NULL;
