-- Ashes of Empire: password reset (UC-030).
-- Source of truth: spec/datamodel/datamodel.md.
-- Portable SQL for MariaDB and H2 (MariaDB mode).

-- ---------------------------------------------------------------------------
-- Reset links (UC-030 BR-03)
-- ---------------------------------------------------------------------------
-- Same shape as email_confirmation, but a table of its own: reset links have
-- their own validity and rate limit, and one kind can never be used as the other.

CREATE TABLE password_reset (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    user_id         BIGINT      NOT NULL,
    token_hash      VARCHAR(64) NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    expires_at      DATETIME(6) NOT NULL,
    used_at         DATETIME(6),
    invalidated_at  DATETIME(6),
    CONSTRAINT pk_password_reset PRIMARY KEY (id),
    CONSTRAINT uq_password_reset_token UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES app_user (id) ON DELETE CASCADE,
    CONSTRAINT ck_password_reset_expiry CHECK (expires_at > created_at)
);
CREATE INDEX ix_password_reset_user ON password_reset (user_id, created_at);

-- ---------------------------------------------------------------------------
-- Explicit email confirmation (UC-028 BR-06, UC-030 BR-06)
-- ---------------------------------------------------------------------------
-- Until now "confirmed" was derived from a used confirmation link. A password
-- reset also confirms the email without using such a link, and admins created
-- at startup (UC-029) never had one. NULL: email not confirmed yet.

ALTER TABLE app_user ADD COLUMN email_confirmed_at DATETIME(6);

-- Accounts that confirmed with a link.
UPDATE app_user SET email_confirmed_at =
    (SELECT MIN(c.used_at) FROM email_confirmation c WHERE c.user_id = app_user.id);

-- Accounts that never needed a link (initial admin, accounts from before UC-028).
UPDATE app_user SET email_confirmed_at = created_at
    WHERE email_confirmed_at IS NULL
      AND NOT EXISTS (SELECT 1 FROM email_confirmation c WHERE c.user_id = app_user.id);
