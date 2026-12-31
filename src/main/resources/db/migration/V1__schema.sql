-- Ashes of Empire: schema (consolidated before the first deployment).
-- Source of truth: spec/datamodel/datamodel.md.
-- Portable SQL for MariaDB and H2 (MariaDB mode). Enumerations are VARCHAR + CHECK.
-- Reserved words avoided: user, value, key, rank, number, text, turn.

-- ---------------------------------------------------------------------------
-- Platform
-- ---------------------------------------------------------------------------

-- Accounts (UC-001, UC-028, UC-029, UC-030).
-- Collations differ between MariaDB (case-insensitive) and H2 (case-sensitive), so
-- uniqueness is enforced on normalized values (UC-028 BR-01, BR-02):
--   username_key = lower-case username (username keeps the spelling the user chose)
--   email        = trimmed, lower-case address (stored normalized)
-- role: USER for every ordinary account; ADMIN for the one admin of the installation.
-- Game master and player are parts per game, not roles (datamodel.md,
-- "Roles and Game Membership").
-- email_confirmed_at: NULL while the email is not confirmed; set by a confirmation
-- link (UC-028), a password reset (UC-030) or for the initial admin (UC-029).
-- signup_warning_sent_at: when the owner was last warned that someone tried to sign
-- up with their email address (UC-028 BR-12); NULL: never warned.
-- language: the account's language (UC-036 BR-04); NULL: follow the browser.

CREATE TABLE app_user (
    id                      BIGINT       NOT NULL AUTO_INCREMENT,
    username                VARCHAR(50)  NOT NULL,
    username_key            VARCHAR(50)  NOT NULL,
    password_hash           VARCHAR(255),
    email                   VARCHAR(255) NOT NULL,
    role                    VARCHAR(10)  NOT NULL,
    enabled                 BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at              DATETIME(6)  NOT NULL,
    email_confirmed_at      DATETIME(6),
    signup_warning_sent_at  DATETIME(6),
    anonymized_at           DATETIME(6),
    language                VARCHAR(10),
    PRIMARY KEY (id),
    CONSTRAINT uq_app_user_username UNIQUE (username),
    CONSTRAINT uq_app_user_username_key UNIQUE (username_key),
    CONSTRAINT uq_app_user_email UNIQUE (email),
    CONSTRAINT ck_app_user_role CHECK (role IN ('USER', 'ADMIN'))
);

-- Email confirmation links (UC-028 BR-07, BR-09, BR-10).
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
    PRIMARY KEY (id),
    CONSTRAINT uq_email_confirmation_token UNIQUE (token_hash),
    CONSTRAINT fk_email_confirmation_user FOREIGN KEY (user_id) REFERENCES app_user (id) ON DELETE CASCADE,
    CONSTRAINT ck_email_confirmation_expiry CHECK (expires_at > created_at)
);

CREATE INDEX ix_email_confirmation_user ON email_confirmation (user_id, created_at);

-- Password reset links (UC-030 BR-03).
-- Same shape as email_confirmation, but a table of its own: reset links have their
-- own validity and rate limit, and one kind can never be used as the other.

CREATE TABLE password_reset (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    user_id         BIGINT      NOT NULL,
    token_hash      VARCHAR(64) NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    expires_at      DATETIME(6) NOT NULL,
    used_at         DATETIME(6),
    invalidated_at  DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_password_reset_token UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES app_user (id) ON DELETE CASCADE,
    CONSTRAINT ck_password_reset_expiry CHECK (expires_at > created_at)
);

CREATE INDEX ix_password_reset_user ON password_reset (user_id, created_at);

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

-- Application settings (UC-028 AF-10, BR-11).
-- Key/value store for settings the admin changes at runtime. Values are text;
-- booleans are 'true' / 'false'.

CREATE TABLE app_setting (
    setting_key         VARCHAR(50)  NOT NULL,
    setting_value       VARCHAR(255) NOT NULL,
    updated_at          DATETIME(6),
    updated_by_user_id  BIGINT,
    PRIMARY KEY (setting_key),
    CONSTRAINT fk_app_setting_updated_by FOREIGN KEY (updated_by_user_id) REFERENCES app_user (id) ON DELETE SET NULL
);

-- Registration is closed on a new installation (UC-028 BR-11).
INSERT INTO app_setting (setting_key, setting_value) VALUES ('REGISTRATION_OPEN', 'false');

-- ---------------------------------------------------------------------------
-- Reference data (same for every game; seeded by V2)
-- ---------------------------------------------------------------------------

CREATE TABLE planet_template (
    planet_number               INT          NOT NULL,
    default_name                VARCHAR(15)  NOT NULL,
    category                    VARCHAR(15)  NOT NULL,
    initial_owner_player_number INT,
    initial_workforce           INT          NOT NULL,
    initial_production_rate     DECIMAL(7,3) NOT NULL,
    initial_pdu                 INT          NOT NULL,
    initial_fighters            INT          NOT NULL,
    initial_transporters        INT          NOT NULL,
    map_x                       INT          NOT NULL,
    map_y                       INT          NOT NULL,
    PRIMARY KEY (planet_number),
    CONSTRAINT ck_planet_template_number CHECK (planet_number BETWEEN 1 AND 40),
    CONSTRAINT ck_planet_template_category CHECK (category IN ('HOME', 'ORIGIN_COLONY', 'NEUTRAL')),
    CONSTRAINT ck_planet_template_owner CHECK (initial_owner_player_number IS NULL OR initial_owner_player_number BETWEEN 1 AND 8)
);

-- distance 0..3 = D .. D+3; travel time in turns = distance + 1 (derived).
CREATE TABLE planet_distance (
    from_planet INT NOT NULL,
    to_planet   INT NOT NULL,
    distance    INT NOT NULL,
    PRIMARY KEY (from_planet, to_planet),
    CONSTRAINT fk_planet_distance_from FOREIGN KEY (from_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_planet_distance_to   FOREIGN KEY (to_planet)   REFERENCES planet_template (planet_number),
    CONSTRAINT ck_planet_distance_range CHECK (distance BETWEEN 0 AND 3),
    CONSTRAINT ck_planet_distance_self  CHECK (from_planet <> to_planet)
);

CREATE TABLE cargo_type (
    code              VARCHAR(2)  NOT NULL,
    good              VARCHAR(10) NOT NULL,
    quantity_per_ship INT         NOT NULL,
    PRIMARY KEY (code),
    CONSTRAINT ck_cargo_type_good CHECK (good IN ('WORKFORCE', 'PDU', 'FP', 'OP', 'RP', 'FUEL', 'ORE', 'RARE', 'FY', 'TY'))
);

-- ---------------------------------------------------------------------------
-- Waiting lists
-- ---------------------------------------------------------------------------

CREATE TABLE waiting_list_entry (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    user_id       BIGINT      NOT NULL,
    list_type     VARCHAR(10) NOT NULL,
    list_position INT         NOT NULL,
    created_at    DATETIME(6) NOT NULL,
    status        VARCHAR(10) NOT NULL,
    -- UC-010 BR-08: optional game wishes, new-game list only; NULL = no preference
    turn_interval_wish    INT,
    early_evaluation_wish BOOLEAN,
    PRIMARY KEY (id),
    CONSTRAINT fk_waiting_list_entry_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT ck_waiting_list_entry_type CHECK (list_type IN ('NEW_GAME', 'STANDBY')),
    CONSTRAINT ck_waiting_list_entry_status CHECK (status IN ('WAITING', 'ASSIGNED', 'DECLINED', 'WITHDRAWN')),
    CONSTRAINT ck_waiting_list_entry_interval CHECK (turn_interval_wish BETWEEN 1 AND 28),
    CONSTRAINT ck_waiting_list_entry_wishes CHECK (list_type = 'NEW_GAME'
        OR (turn_interval_wish IS NULL AND early_evaluation_wish IS NULL))
);
CREATE INDEX ix_waiting_list_entry_list ON waiting_list_entry (list_type, status, list_position);

CREATE TABLE home_planet_preference (
    id                    BIGINT NOT NULL AUTO_INCREMENT,
    waiting_list_entry_id BIGINT NOT NULL,
    preference_rank       INT    NOT NULL,
    planet_number         INT    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_home_planet_preference_entry  FOREIGN KEY (waiting_list_entry_id) REFERENCES waiting_list_entry (id),
    CONSTRAINT fk_home_planet_preference_planet FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT uq_home_planet_preference_rank   UNIQUE (waiting_list_entry_id, preference_rank),
    CONSTRAINT uq_home_planet_preference_planet UNIQUE (waiting_list_entry_id, planet_number),
    CONSTRAINT ck_home_planet_preference_rank   CHECK (preference_rank BETWEEN 1 AND 8),
    CONSTRAINT ck_home_planet_preference_home   CHECK (planet_number BETWEEN 1 AND 8)
);

-- ---------------------------------------------------------------------------
-- Games and turns
-- ---------------------------------------------------------------------------

CREATE TABLE game (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    game_number         INT          NOT NULL,
    name                VARCHAR(100) NOT NULL,
    status              VARCHAR(10)  NOT NULL,
    game_master_user_id BIGINT       NOT NULL,
    current_turn_number INT          NOT NULL DEFAULT 0,
    planned_turn_count  INT,
    created_at          DATETIME(6)  NOT NULL,
    started_at          DATETIME(6),
    ended_at            DATETIME(6),
    end_reason          VARCHAR(20),
    end_message         VARCHAR(500),
    winner_empire_id    BIGINT,
    neutral_strategy    VARCHAR(30)  NOT NULL DEFAULT 'CLASSIC',
    -- UC-011 BR-13: days from the end of an evaluation to the next deadline
    turn_interval_days  INT          NOT NULL DEFAULT 7,
    -- UC-020 AF-2: evaluate one hour after the last change once all orders are in
    early_evaluation    BOOLEAN      NOT NULL DEFAULT FALSE,
    random_seed         BIGINT       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_game_number UNIQUE (game_number),
    CONSTRAINT fk_game_master FOREIGN KEY (game_master_user_id) REFERENCES app_user (id),
    CONSTRAINT ck_game_status CHECK (status IN ('SETUP', 'ACTIVE', 'ENDED')),
    CONSTRAINT ck_game_end_reason CHECK (end_reason IS NULL OR end_reason IN ('TURN_LIMIT', 'PLANET_VICTORY', 'MAJORITY_ABORT', 'GM_ABORT')),
    CONSTRAINT ck_game_planned_turns CHECK (planned_turn_count IS NULL OR planned_turn_count BETWEEN 10 AND 30),
    CONSTRAINT ck_game_turn_interval CHECK (turn_interval_days BETWEEN 1 AND 28)
);

CREATE TABLE game_turn (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    game_id      BIGINT      NOT NULL,
    turn_number  INT         NOT NULL,
    deadline     DATETIME(6),
    status       VARCHAR(10) NOT NULL,
    opened_at    DATETIME(6) NOT NULL,
    evaluated_at DATETIME(6),
    random_seed  BIGINT      NOT NULL,
    -- UC-021 AF-1: the last evaluation failed; the sheets stay locked until the GM retries
    evaluation_failed_at DATETIME(6),
    evaluation_error     VARCHAR(500),
    -- UC-027: for the GM only: neutral fleet launches and warnings about strategy plans, one per line
    neutral_notes        TEXT,
    PRIMARY KEY (id),
    CONSTRAINT fk_game_turn_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT uq_game_turn_number UNIQUE (game_id, turn_number),
    CONSTRAINT ck_game_turn_number CHECK (turn_number >= 0),
    CONSTRAINT ck_game_turn_status CHECK (status IN ('OPEN', 'EVALUATING', 'EVALUATED', 'CLOSED'))
);

CREATE TABLE rule_variant (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    game_id         BIGINT       NOT NULL,
    variant_key     VARCHAR(50)  NOT NULL,
    variant_value   VARCHAR(255) NOT NULL,
    decided_in_turn INT          NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_rule_variant_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT uq_rule_variant_key UNIQUE (game_id, variant_key)
);

-- ---------------------------------------------------------------------------
-- Empires and diplomacy
-- ---------------------------------------------------------------------------

CREATE TABLE empire (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    game_id         BIGINT      NOT NULL,
    player_number   INT         NOT NULL,
    user_id         BIGINT,
    status          VARCHAR(10) NOT NULL,
    consecutive_nmr INT         NOT NULL DEFAULT 0,
    joined_at       DATETIME(6),
    -- UC-024 step 4: a VACANT seat offered to a stand-by player, until they accept or decline
    offered_entry_id BIGINT,
    offered_at      DATETIME(6),
    -- UC-034: the bot type playing this seat; NULL for a human seat. A bot seat has no user.
    bot_type        VARCHAR(40),
    PRIMARY KEY (id),
    CONSTRAINT fk_empire_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_empire_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT fk_empire_offered_entry FOREIGN KEY (offered_entry_id) REFERENCES waiting_list_entry (id),
    CONSTRAINT uq_empire_offered_entry UNIQUE (offered_entry_id),
    CONSTRAINT uq_empire_player UNIQUE (game_id, player_number),
    CONSTRAINT ck_empire_player CHECK (player_number BETWEEN 1 AND 8),
    CONSTRAINT ck_empire_status CHECK (status IN ('ACTIVE', 'ELIMINATED', 'RESIGNED', 'VACANT')),
    CONSTRAINT ck_empire_bot CHECK (bot_type IS NULL OR user_id IS NULL)
);
CREATE INDEX ix_empire_user ON empire (user_id);

ALTER TABLE game ADD CONSTRAINT fk_game_winner FOREIGN KEY (winner_empire_id) REFERENCES empire (id);

-- UC-024: who gave up or lost a seat; they are never offered a seat in that game again
CREATE TABLE seat_departure (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    empire_id   BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    reason      VARCHAR(10) NOT NULL,
    departed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_seat_departure_empire FOREIGN KEY (empire_id) REFERENCES empire (id),
    CONSTRAINT fk_seat_departure_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT ck_seat_departure_reason CHECK (reason IN ('LEFT', 'REMOVED'))
);
CREATE INDEX ix_seat_departure_user ON seat_departure (user_id);

CREATE TABLE empire_turn_state (
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    empire_id          BIGINT      NOT NULL,
    turn_id            BIGINT      NOT NULL,
    ruler_name         VARCHAR(30) NOT NULL, -- UC-017 BR-03: names of up to 30 characters
    empire_name        VARCHAR(30) NOT NULL,
    home_planet_number INT         NOT NULL,
    political_points   INT         NOT NULL,
    fighter_morale     INT         NOT NULL,
    transporter_morale INT         NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_empire_turn_state_empire FOREIGN KEY (empire_id) REFERENCES empire (id),
    CONSTRAINT fk_empire_turn_state_turn   FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_empire_turn_state_home   FOREIGN KEY (home_planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT uq_empire_turn_state UNIQUE (empire_id, turn_id),
    CONSTRAINT ck_empire_turn_state_fm CHECK (fighter_morale BETWEEN 50 AND 150),
    CONSTRAINT ck_empire_turn_state_tm CHECK (transporter_morale BETWEEN 50 AND 150)
);

CREATE TABLE political_relation (
    id             BIGINT NOT NULL AUTO_INCREMENT,
    game_id        BIGINT NOT NULL,
    turn_id        BIGINT NOT NULL,
    from_empire_id BIGINT NOT NULL,
    to_empire_id   BIGINT NOT NULL,
    declared_value INT    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_political_relation_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_political_relation_turn FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_political_relation_from FOREIGN KEY (from_empire_id) REFERENCES empire (id),
    CONSTRAINT fk_political_relation_to   FOREIGN KEY (to_empire_id) REFERENCES empire (id),
    CONSTRAINT uq_political_relation UNIQUE (turn_id, from_empire_id, to_empire_id),
    CONSTRAINT ck_political_relation_value CHECK (declared_value BETWEEN 0 AND 2),
    CONSTRAINT ck_political_relation_self  CHECK (from_empire_id <> to_empire_id)
);

-- ---------------------------------------------------------------------------
-- Planets, fleets, cargo (snapshots per turn)
-- ---------------------------------------------------------------------------

CREATE TABLE planet_turn_state (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    game_id           BIGINT       NOT NULL,
    turn_id           BIGINT       NOT NULL,
    planet_number     INT          NOT NULL,
    owner_empire_id   BIGINT,
    name              VARCHAR(30)  NOT NULL,
    workforce         INT          NOT NULL,
    production_rate   DECIMAL(7,3) NOT NULL,
    morale            INT          NOT NULL,
    pdu               INT          NOT NULL,
    fuel_plants       INT          NOT NULL,
    ore_plants        INT          NOT NULL,
    rare_plants       INT          NOT NULL,
    fighter_yards     INT          NOT NULL,
    transporter_yards INT          NOT NULL,
    fuel              INT          NOT NULL,
    ore               INT          NOT NULL,
    rare              INT          NOT NULL,
    gip_high_water    INT          NOT NULL,
    neutral_strategy  VARCHAR(30),
    gip               INT          NOT NULL,
    home_defense      INT          NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_planet_turn_state_game   FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_planet_turn_state_turn   FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_planet_turn_state_planet FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_planet_turn_state_owner  FOREIGN KEY (owner_empire_id) REFERENCES empire (id),
    CONSTRAINT uq_planet_turn_state UNIQUE (turn_id, planet_number),
    CONSTRAINT ck_planet_turn_state_morale CHECK (morale BETWEEN 0 AND 250),
    CONSTRAINT ck_planet_turn_state_amounts CHECK (workforce >= 0 AND pdu >= 0 AND fuel_plants >= 0 AND ore_plants >= 0
        AND rare_plants >= 0 AND fighter_yards >= 0 AND transporter_yards >= 0 AND fuel >= 0 AND ore >= 0 AND rare >= 0),
    CONSTRAINT ck_planet_turn_state_strategy CHECK (owner_empire_id IS NULL OR neutral_strategy IS NULL)
);
CREATE INDEX ix_planet_turn_state_owner ON planet_turn_state (turn_id, owner_empire_id);

-- turns_remaining 0 = in orbit (I), 1 = D, ..., 4 = D+3. owner NULL = Neutral.
CREATE TABLE fleet (
    id                 BIGINT  NOT NULL AUTO_INCREMENT,
    game_id            BIGINT  NOT NULL,
    turn_id            BIGINT  NOT NULL,
    owner_empire_id    BIGINT,
    fighters           INT     NOT NULL,
    transporters       INT     NOT NULL,
    origin_planet      INT     NOT NULL,
    destination_planet INT     NOT NULL,
    turns_remaining    INT     NOT NULL,
    is_retreat         BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    CONSTRAINT fk_fleet_game        FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_fleet_turn        FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_fleet_owner       FOREIGN KEY (owner_empire_id) REFERENCES empire (id),
    CONSTRAINT fk_fleet_origin      FOREIGN KEY (origin_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_fleet_destination FOREIGN KEY (destination_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT ck_fleet_ships CHECK (fighters >= 0 AND transporters >= 0 AND fighters + transporters > 0),
    CONSTRAINT ck_fleet_turns CHECK (turns_remaining BETWEEN 0 AND 5)
);
CREATE INDEX ix_fleet_turn_destination ON fleet (turn_id, destination_planet);

-- Cargo has no owner while in flight (rulebook 6.35). turns_remaining 0 = waiting (D+0).
CREATE TABLE cargo_shipment (
    id                 BIGINT     NOT NULL AUTO_INCREMENT,
    game_id            BIGINT     NOT NULL,
    turn_id            BIGINT     NOT NULL,
    cargo_type         VARCHAR(2) NOT NULL,
    ship_count         INT        NOT NULL,
    origin_planet      INT        NOT NULL,
    destination_planet INT        NOT NULL,
    turns_remaining    INT        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_cargo_shipment_game        FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_cargo_shipment_turn        FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_cargo_shipment_type        FOREIGN KEY (cargo_type) REFERENCES cargo_type (code),
    CONSTRAINT fk_cargo_shipment_origin      FOREIGN KEY (origin_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_cargo_shipment_destination FOREIGN KEY (destination_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT ck_cargo_shipment_count CHECK (ship_count > 0),
    CONSTRAINT ck_cargo_shipment_turns CHECK (turns_remaining BETWEEN 0 AND 4)
);
CREATE INDEX ix_cargo_shipment_turn ON cargo_shipment (turn_id, destination_planet);

-- ---------------------------------------------------------------------------
-- Orders (Befehlsblatt)
-- ---------------------------------------------------------------------------

CREATE TABLE order_sheet (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    empire_id        BIGINT      NOT NULL,
    turn_id          BIGINT      NOT NULL,
    status           VARCHAR(10) NOT NULL,
    submitted_at     DATETIME(6),
    game_length_vote INT,
    PRIMARY KEY (id),
    CONSTRAINT fk_order_sheet_empire FOREIGN KEY (empire_id) REFERENCES empire (id),
    CONSTRAINT fk_order_sheet_turn   FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT uq_order_sheet UNIQUE (empire_id, turn_id),
    CONSTRAINT ck_order_sheet_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'PROCESSED')),
    CONSTRAINT ck_order_sheet_length_vote CHECK (game_length_vote IS NULL OR game_length_vote BETWEEN 10 AND 30)
);

CREATE TABLE production_order (
    id                BIGINT NOT NULL AUTO_INCREMENT,
    order_sheet_id    BIGINT NOT NULL,
    planet_number     INT    NOT NULL,
    pdu               INT    NOT NULL DEFAULT 0,
    fuel_plants       INT    NOT NULL DEFAULT 0,
    ore_plants        INT    NOT NULL DEFAULT 0,
    rare_plants       INT    NOT NULL DEFAULT 0,
    fighter_yards     INT    NOT NULL DEFAULT 0,
    transporter_yards INT    NOT NULL DEFAULT 0,
    fighters          INT    NOT NULL DEFAULT 0,
    transporters      INT    NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_production_order_sheet  FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_production_order_planet FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT uq_production_order UNIQUE (order_sheet_id, planet_number),
    CONSTRAINT ck_production_order_amounts CHECK (pdu >= 0 AND fuel_plants >= 0 AND ore_plants >= 0 AND rare_plants >= 0
        AND fighter_yards >= 0 AND transporter_yards >= 0 AND fighters >= 0 AND transporters >= 0)
);

CREATE TABLE flight_order (
    id                 BIGINT NOT NULL AUTO_INCREMENT,
    order_sheet_id     BIGINT NOT NULL,
    origin_planet      INT    NOT NULL,
    destination_planet INT    NOT NULL,
    fighters           INT    NOT NULL DEFAULT 0,
    transporters       INT    NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_flight_order_sheet       FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_flight_order_origin      FOREIGN KEY (origin_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_flight_order_destination FOREIGN KEY (destination_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT ck_flight_order_route CHECK (origin_planet <> destination_planet),
    CONSTRAINT ck_flight_order_ships CHECK (fighters >= 0 AND transporters >= 0 AND fighters + transporters > 0)
);

CREATE TABLE cargo_order (
    id                 BIGINT     NOT NULL AUTO_INCREMENT,
    order_sheet_id     BIGINT     NOT NULL,
    origin_planet      INT        NOT NULL,
    cargo_type         VARCHAR(2) NOT NULL,
    ship_count         INT        NOT NULL,
    destination_planet INT        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_cargo_order_sheet       FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_cargo_order_type        FOREIGN KEY (cargo_type) REFERENCES cargo_type (code),
    CONSTRAINT fk_cargo_order_origin      FOREIGN KEY (origin_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_cargo_order_destination FOREIGN KEY (destination_planet) REFERENCES planet_template (planet_number),
    CONSTRAINT ck_cargo_order_route CHECK (origin_planet <> destination_planet),
    CONSTRAINT ck_cargo_order_count CHECK (ship_count > 0)
);

CREATE TABLE relation_order (
    id               BIGINT NOT NULL AUTO_INCREMENT,
    order_sheet_id   BIGINT NOT NULL,
    target_empire_id BIGINT NOT NULL,
    new_value        INT    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_relation_order_sheet  FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_relation_order_target FOREIGN KEY (target_empire_id) REFERENCES empire (id),
    CONSTRAINT uq_relation_order UNIQUE (order_sheet_id, target_empire_id),
    CONSTRAINT ck_relation_order_value CHECK (new_value BETWEEN 0 AND 2)
);

CREATE TABLE home_planet_order (
    id             BIGINT NOT NULL AUTO_INCREMENT,
    order_sheet_id BIGINT NOT NULL,
    planet_number  INT    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_home_planet_order_sheet  FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_home_planet_order_planet FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT uq_home_planet_order UNIQUE (order_sheet_id)
);

CREATE TABLE rename_order (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    order_sheet_id BIGINT      NOT NULL,
    target         VARCHAR(10) NOT NULL,
    planet_number  INT,
    new_name       VARCHAR(30) NOT NULL,
    -- UC-025 AF-2: rejected by the game master; the previous name stays
    rejected       BOOLEAN     NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    CONSTRAINT fk_rename_order_sheet  FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_rename_order_planet FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT ck_rename_order_target CHECK (target IN ('RULER', 'EMPIRE', 'PLANET')),
    CONSTRAINT ck_rename_order_planet CHECK ((target = 'PLANET') = (planet_number IS NOT NULL))
);

CREATE TABLE political_points_order (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    order_sheet_id BIGINT      NOT NULL,
    action         VARCHAR(15) NOT NULL,
    planet_number  INT,
    points         INT         NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_political_points_order_sheet  FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_political_points_order_planet FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT ck_political_points_order_action CHECK (action IN ('SPY', 'RESEARCH_PR', 'RESEARCH_FM', 'RESEARCH_TM')),
    CONSTRAINT ck_political_points_order_points CHECK (points > 0)
);

-- ---------------------------------------------------------------------------
-- Votes
-- ---------------------------------------------------------------------------

CREATE TABLE vote (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    game_id        BIGINT       NOT NULL,
    opened_in_turn INT          NOT NULL,
    vote_type      VARCHAR(15)  NOT NULL,
    question       VARCHAR(500) NOT NULL,
    min_value      INT          NOT NULL,
    max_value      INT          NOT NULL,
    status         VARCHAR(10)  NOT NULL,
    result         INT,
    PRIMARY KEY (id),
    CONSTRAINT fk_vote_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT ck_vote_type CHECK (vote_type IN ('GAME_LENGTH', 'EXTENSION', 'ABORT', 'RULE_QUESTION')),
    CONSTRAINT ck_vote_status CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT ck_vote_range CHECK (min_value <= max_value)
);

CREATE TABLE vote_ballot (
    id             BIGINT NOT NULL AUTO_INCREMENT,
    order_sheet_id BIGINT NOT NULL,
    vote_id        BIGINT NOT NULL,
    ballot_value   INT    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_vote_ballot_sheet FOREIGN KEY (order_sheet_id) REFERENCES order_sheet (id) ON DELETE CASCADE,
    CONSTRAINT fk_vote_ballot_vote  FOREIGN KEY (vote_id) REFERENCES vote (id),
    CONSTRAINT uq_vote_ballot UNIQUE (order_sheet_id, vote_id)
);

-- ---------------------------------------------------------------------------
-- Communication
-- ---------------------------------------------------------------------------

CREATE TABLE news_item (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    game_id             BIGINT       NOT NULL,
    turn_id             BIGINT       NOT NULL,
    source              VARCHAR(15)  NOT NULL,
    category            VARCHAR(20)  NOT NULL,
    author_empire_id    BIGINT,
    signature           VARCHAR(50),
    body                TEXT         NOT NULL,
    -- System news as a message with parameters, shown in each reader's language (UC-036 BR-07);
    -- body keeps the English text. NULL for news written by people.
    message_key         VARCHAR(100),
    message_args        TEXT,
    recipient_empire_id BIGINT,
    review_status       VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    rejection_reason    VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_news_item_game      FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_news_item_turn      FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_news_item_author    FOREIGN KEY (author_empire_id) REFERENCES empire (id),
    CONSTRAINT fk_news_item_recipient FOREIGN KEY (recipient_empire_id) REFERENCES empire (id),
    CONSTRAINT ck_news_item_source CHECK (source IN ('SYSTEM', 'GAME_MASTER', 'PLAYER')),
    CONSTRAINT ck_news_item_category CHECK (category IN ('REVOLT', 'REVOLUTION', 'OWNERSHIP_CHANGE', 'SHORTAGE', 'NMR',
        'PLAYER_CHANGE', 'ELIMINATION', 'VOTE', 'EDITORIAL', 'SCHEDULE', 'GAME_END', 'PRESS')),
    CONSTRAINT ck_news_item_review CHECK (review_status IN ('PENDING', 'PUBLISHED', 'REJECTED'))
);
CREATE INDEX ix_news_item_turn ON news_item (turn_id, review_status);

CREATE TABLE secret_message (
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    game_id             BIGINT      NOT NULL,
    turn_id             BIGINT      NOT NULL,
    sender_empire_id    BIGINT      NOT NULL,
    recipient_empire_id BIGINT      NOT NULL,
    body                TEXT        NOT NULL,
    is_express          BOOLEAN     NOT NULL DEFAULT FALSE,
    show_sender         BOOLEAN     NOT NULL DEFAULT TRUE,
    delivered_at        DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_secret_message_game      FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_secret_message_turn      FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_secret_message_sender    FOREIGN KEY (sender_empire_id) REFERENCES empire (id),
    CONSTRAINT fk_secret_message_recipient FOREIGN KEY (recipient_empire_id) REFERENCES empire (id),
    CONSTRAINT ck_secret_message_self CHECK (sender_empire_id <> recipient_empire_id)
);
CREATE INDEX ix_secret_message_recipient ON secret_message (recipient_empire_id, turn_id);

-- ---------------------------------------------------------------------------
-- Evaluation results
-- ---------------------------------------------------------------------------

CREATE TABLE combat_report (
    id                       BIGINT        NOT NULL AUTO_INCREMENT,
    game_id                  BIGINT        NOT NULL,
    turn_id                  BIGINT        NOT NULL,
    planet_number            INT           NOT NULL,
    owner_empire_id          BIGINT,
    pdu                      INT           NOT NULL,
    attack_strength          DECIMAL(12,2),
    attacking_fighters       INT,
    defense_strength         DECIMAL(12,2),
    defending_fighters       INT,
    superiority              DECIMAL(5,3),
    landing_attack_strength  DECIMAL(12,2),
    landing_defense_strength DECIMAL(12,2),
    pdu_lost                 INT,
    new_owner_empire_id      BIGINT,
    new_planet_name          VARCHAR(30),
    -- What became of the planet (UC-022 BR-08): HELD, CONQUERED or BROKE_AWAY
    outcome                  VARCHAR(10)   NOT NULL DEFAULT 'HELD',
    PRIMARY KEY (id),
    CONSTRAINT fk_combat_report_game      FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_combat_report_turn      FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_combat_report_planet    FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_combat_report_owner     FOREIGN KEY (owner_empire_id) REFERENCES empire (id),
    CONSTRAINT fk_combat_report_new_owner FOREIGN KEY (new_owner_empire_id) REFERENCES empire (id),
    CONSTRAINT uq_combat_report UNIQUE (turn_id, planet_number)
);

CREATE TABLE combat_participant (
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    combat_report_id    BIGINT      NOT NULL,
    empire_id           BIGINT,
    stance              VARCHAR(10) NOT NULL,
    fighters            INT         NOT NULL,
    transporters        INT         NOT NULL,
    fighters_lost       INT         NOT NULL DEFAULT 0,
    transporters_lost   INT         NOT NULL DEFAULT 0,
    fled_to_home_planet INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_combat_participant_report FOREIGN KEY (combat_report_id) REFERENCES combat_report (id) ON DELETE CASCADE,
    CONSTRAINT fk_combat_participant_empire FOREIGN KEY (empire_id) REFERENCES empire (id),
    CONSTRAINT ck_combat_participant_stance CHECK (stance IN ('ATTACKS', 'NEUTRAL', 'DEFENDS'))
);

CREATE TABLE spy_report (
    id                            BIGINT NOT NULL AUTO_INCREMENT,
    game_id                       BIGINT NOT NULL,
    turn_id                       BIGINT NOT NULL,
    empire_id                     BIGINT NOT NULL,
    planet_number                 INT    NOT NULL,
    snapshot_planet_turn_state_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_spy_report_game     FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_spy_report_turn     FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_spy_report_empire   FOREIGN KEY (empire_id) REFERENCES empire (id),
    CONSTRAINT fk_spy_report_planet   FOREIGN KEY (planet_number) REFERENCES planet_template (planet_number),
    CONSTRAINT fk_spy_report_snapshot FOREIGN KEY (snapshot_planet_turn_state_id) REFERENCES planet_turn_state (id)
);

CREATE TABLE gnp_entry (
    id                     BIGINT       NOT NULL AUTO_INCREMENT,
    game_id                BIGINT       NOT NULL,
    turn_id                BIGINT       NOT NULL,
    empire_id              BIGINT       NOT NULL,
    planets                INT          NOT NULL,
    fuel_plants            INT          NOT NULL,
    ore_plants             INT          NOT NULL,
    rare_plants            INT          NOT NULL,
    fighter_yards          INT          NOT NULL,
    transporter_yards      INT          NOT NULL,
    pdu                    INT          NOT NULL,
    stock_piles            INT          NOT NULL,
    fighters               INT          NOT NULL,
    transporters           INT          NOT NULL,
    gip                    INT          NOT NULL,
    political_points       INT          NOT NULL,
    rank_planets           INT          NOT NULL,
    rank_fuel_plants       INT          NOT NULL,
    rank_ore_plants        INT          NOT NULL,
    rank_rare_plants       INT          NOT NULL,
    rank_fighter_yards     INT          NOT NULL,
    rank_transporter_yards INT          NOT NULL,
    rank_pdu               INT          NOT NULL,
    rank_stock_piles       INT          NOT NULL,
    rank_fighters          INT          NOT NULL,
    rank_transporters      INT          NOT NULL,
    rank_gip               INT          NOT NULL,
    rank_political_points  INT          NOT NULL,
    gnp                    DECIMAL(6,4) NOT NULL,
    gnp_position           INT          NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_gnp_entry_game   FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_gnp_entry_turn   FOREIGN KEY (turn_id) REFERENCES game_turn (id),
    CONSTRAINT fk_gnp_entry_empire FOREIGN KEY (empire_id) REFERENCES empire (id),
    CONSTRAINT uq_gnp_entry UNIQUE (turn_id, empire_id)
);

CREATE TABLE hall_of_fame_entry (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    game_id      BIGINT       NOT NULL,
    final_rank   INT          NOT NULL,
    final_gnp    DECIMAL(6,4) NOT NULL,
    victory_type VARCHAR(20),
    PRIMARY KEY (id),
    CONSTRAINT fk_hall_of_fame_entry_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT fk_hall_of_fame_entry_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT uq_hall_of_fame_entry UNIQUE (game_id, user_id),
    CONSTRAINT ck_hall_of_fame_entry_victory CHECK (victory_type IS NULL OR victory_type IN ('TURN_LIMIT', 'PLANET_VICTORY', 'MAJORITY_ABORT', 'GM_ABORT'))
);
