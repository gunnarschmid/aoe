-- Ruler, empire and planet names may have up to 30 characters (UC-017 BR-03).
-- The planets' default names (planet_template.default_name) stay as they are.
ALTER TABLE empire_turn_state MODIFY COLUMN ruler_name VARCHAR(30) NOT NULL;
ALTER TABLE empire_turn_state MODIFY COLUMN empire_name VARCHAR(30) NOT NULL;
ALTER TABLE planet_turn_state MODIFY COLUMN name VARCHAR(30) NOT NULL;
ALTER TABLE rename_order MODIFY COLUMN new_name VARCHAR(30) NOT NULL;
ALTER TABLE combat_report MODIFY COLUMN new_planet_name VARCHAR(30);
