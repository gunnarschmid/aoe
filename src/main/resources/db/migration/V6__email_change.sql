-- Pending changes of an account's email address (UC-037 BR-06).
-- Same shape as email_confirmation and password_reset, plus the new address: the
-- account's address changes only when the link sent to the new address is clicked.

CREATE TABLE email_change (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL,
    new_email       VARCHAR(255) NOT NULL,
    token_hash      VARCHAR(64)  NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    expires_at      DATETIME(6)  NOT NULL,
    used_at         DATETIME(6),
    invalidated_at  DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_email_change_token UNIQUE (token_hash),
    CONSTRAINT fk_email_change_user FOREIGN KEY (user_id) REFERENCES app_user (id) ON DELETE CASCADE,
    CONSTRAINT ck_email_change_expiry CHECK (expires_at > created_at)
);

CREATE INDEX ix_email_change_user ON email_change (user_id, created_at);
