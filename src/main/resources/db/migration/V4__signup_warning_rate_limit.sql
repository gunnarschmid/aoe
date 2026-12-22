-- Ashes of Empire: rate limit for the sign-up warning email (UC-028 AF-5, BR-12).
-- Source of truth: spec/datamodel/datamodel.md.
-- Portable SQL for MariaDB and H2 (MariaDB mode).

-- When the owner of the account was last warned that someone tried to sign up
-- with their email address. NULL: never warned.
ALTER TABLE app_user ADD COLUMN signup_warning_sent_at DATETIME(6) NULL;
