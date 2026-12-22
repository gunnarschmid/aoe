-- Ordinary accounts get the role USER instead of PLAYER: being a player (or game master)
-- is a part per game, not an account-wide role (spec/datamodel/datamodel.md,
-- "Roles and Game Membership"). ADMIN stays the one account-wide role.

ALTER TABLE app_user DROP CONSTRAINT ck_app_user_role;

UPDATE app_user SET role = 'USER' WHERE role = 'PLAYER';

ALTER TABLE app_user ADD CONSTRAINT ck_app_user_role CHECK (role IN ('USER', 'ADMIN'));
