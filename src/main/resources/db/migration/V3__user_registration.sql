-- Ashes of Empire: user registration (UC-028).
-- Source of truth: spec/datamodel/datamodel.md.
-- Portable SQL for MariaDB and H2 (MariaDB mode).

-- ---------------------------------------------------------------------------
-- Case-insensitive uniqueness of username and email (UC-028 BR-01, BR-02)
-- ---------------------------------------------------------------------------
-- Collations differ between MariaDB (case-insensitive) and H2 (case-sensitive),
-- so uniqueness is enforced on normalized values instead:
--   username_key = lower-case username (username keeps the spelling the user chose)
--   email        = trimmed, lower-case address (stored normalized)

ALTER TABLE app_user ADD COLUMN username_key VARCHAR(50);
UPDATE app_user SET username_key = LOWER(username);
ALTER TABLE app_user MODIFY COLUMN username_key VARCHAR(50) NOT NULL;
ALTER TABLE app_user ADD CONSTRAINT uq_app_user_username_key UNIQUE (username_key);

UPDATE app_user SET email = LOWER(TRIM(email));
ALTER TABLE app_user ADD CONSTRAINT uq_app_user_email UNIQUE (email);

-- ---------------------------------------------------------------------------
-- Email confirmation links (UC-028 BR-07, BR-09, BR-10)
-- ---------------------------------------------------------------------------
-- Only the SHA-256 hash (hex) of the random token is stored. A link is valid while
-- used_at and invalidated_at are NULL and expires_at lies in the future; sending a
-- new link sets invalidated_at on the previous ones. Old rows are kept so that the
-- resend rate limit can be counted; they go with their account (ON DELETE CASCADE).

CREATE TABLE email_confirmation (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    user_id         BIGINT      NOT NULL,
    token_hash      VARCHAR(64) NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    expires_at      DATETIME(6) NOT NULL,
    used_at         DATETIME(6),
    invalidated_at  DATETIME(6),
    CONSTRAINT pk_email_confirmation PRIMARY KEY (id),
    CONSTRAINT uq_email_confirmation_token UNIQUE (token_hash),
    CONSTRAINT fk_email_confirmation_user FOREIGN KEY (user_id) REFERENCES app_user (id) ON DELETE CASCADE,
    CONSTRAINT ck_email_confirmation_expiry CHECK (expires_at > created_at)
);

CREATE INDEX ix_email_confirmation_user ON email_confirmation (user_id, created_at);

-- ---------------------------------------------------------------------------
-- Application settings (UC-028 AF-10, BR-11)
-- ---------------------------------------------------------------------------
-- Key/value store for settings the admin changes at runtime. Values are text;
-- booleans are 'true' / 'false'.

CREATE TABLE app_setting (
    setting_key         VARCHAR(50)  NOT NULL,
    setting_value       VARCHAR(255) NOT NULL,
    updated_at          DATETIME(6),
    updated_by_user_id  BIGINT,
    CONSTRAINT pk_app_setting PRIMARY KEY (setting_key),
    CONSTRAINT fk_app_setting_updated_by FOREIGN KEY (updated_by_user_id) REFERENCES app_user (id) ON DELETE SET NULL
);

-- Registration is closed on a new installation (BR-11).
INSERT INTO app_setting (setting_key, setting_value) VALUES ('REGISTRATION_OPEN', 'false');
