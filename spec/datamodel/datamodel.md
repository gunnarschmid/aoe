# Data Model

> Entity definitions and relationships. Derived from the Ashes of Empire rulebook (`aoe-regeln.pdf`, revision of the 1989 8th edition). Section references like (§6.24) point into that rulebook.

> **Database schema:** `src/main/resources/db/migration/V1__schema.sql` implements this model (table names in snake_case; `User` → `app_user` and `Turn` → `game_turn` because of reserved words). `V2__galaxy_data.sql` seeds the reference data and is generated from `galaxy/*.csv` by `scripts/generate-galaxy-migration.py`. Until the first production release, V1 is edited in place; from then on, every schema change is a new migration (V3, V4, …) and V1 and V2 are never changed again. A development database must be deleted after V1 changes.


## Terminology

The rulebook uses German terms and abbreviations. The data model uses English names. **Note:** the rulebook's "Runde" means one *turn* of a game. One whole game is a "Partie". The use cases call a whole game a **Game** and one evaluation cycle a **Turn**; the word "round" is not used. (An earlier draft of the spec called a game a "Round"; see the mapping at the end.)

| Rulebook (DE) | Abbrev. | Model name |
|---|---|---|
| Partie | – | Game |
| Runde / Zugrunde | – | Turn |
| Spielleiter | SL | Game Master (the User in Game.game_master_user_id; a part per game, not a role) |
| Mitspieler / Herrscher | MS | Empire (a player's seat in a game) |
| Auswertung | – | Turn report (derived from snapshots) |
| Befehlsblatt | – | OrderSheet |
| Zugabgabetermin | ZAT | Turn.deadline |
| Politisches Verhältnis | PV | PoliticalRelation (0 = war, 1 = neutral, 2 = alliance) |
| Politische Punkte | PP | EmpireTurnState.political_points |
| Heimatplanet | HP | EmpireTurnState.home_planet_number |
| Arbeitskraft | A | PlanetTurnState.workforce |
| Produktionsrate | PR | PlanetTurnState.production_rate |
| Planetenmoral | PM% | PlanetTurnState.morale |
| Autonomieanspruch (home defense) | HD | derived: `int((A-1)/40) + 1` |
| Planetary defense units | PDU / PD | PlanetTurnState.pdu |
| Fuel / Ore / Rare plants | FP / OP / RP | PlanetTurnState.fuel_plants … |
| Fighter / Transporter yards | FY / TY | PlanetTurnState.fighter_yards … |
| Fighter / Transporter | FI / TR | Fleet.fighters / Fleet.transporters |
| Frachter (cargo ship) | C0–C9 | CargoShipment |
| Stock piles (FUEL+ORE+RARE) | SP | derived |
| Gross industrial product | GIP | derived (cached in snapshot) |
| Gross national product | GNP | GnpEntry |
| Fighter / Transporter morale | FM% / TM% | EmpireTurnState.fighter_morale / transporter_morale |
| Galactic Media | GM | NewsItem |
| No moves received | NMR | OrderSheet missing → Empire.consecutive_nmr |
| Hall of Fame | HoF | HallOfFameEntry |

## Modelling Principles

- **Static galaxy vs. per-game state.** The 40 planets, their initial values and the distance table are the same in every game (§0.1, §8). They are reference data (`PlanetTemplate`, `PlanetDistance`). Each game copies them into its own state.
- **Snapshots per turn.** Planet, empire and fleet state is stored as one immutable snapshot per turn (`…TurnState`). The turn report for turn *n* is built from the snapshots of turn *n*. Spying (§6.34) returns the snapshot of the previous turn. Past reports never change (§1.7: an evaluation cannot be repeated).
- **Orders are structured.** An `OrderSheet` holds typed order rows rather than one JSON blob. This replaces `TurnData.game_data_json` from the earlier model.
- **Derived values are computed, not entered.** HD, GIP, SP and effective PV come from formulas. They may be cached in the snapshot for reporting but are never edited by hand.
- **Neutral = no owner.** Player 0 / "Neutral" is `owner_empire_id = NULL`. PV to neutral is always 0 (§4.3).
- **Game history is kept.** Accounts that took part in a game are anonymized, never deleted (see below).

## Roles and Game Membership

- **Account-wide role.** `User.role` is ADMIN or USER. There is exactly one ADMIN per installation, created from environment variables (UC-029). Every other account is a USER.
- **Admin rights.** Only the admin creates games, assigns and replaces their game master, disables, re-enables and deletes accounts, and changes the application settings. The admin is never the game master of a game and never holds an Empire.
- **Parts per game.** A user is the game master of a game when `Game.game_master_user_id` points to them, and a player when an `Empire` of that game has their `user_id`. A user can run some games and play in others.
- **One part per game.** In one game a user is either its game master or holds at most one Empire, never both.
- **One game master per game.** Every game has exactly one game master from its creation on. The admin can replace them; the new game master takes over all of the game master's rights in that game at once.
- **Disabling.** A disabled account cannot log in; nothing else about it changes. Before the admin disables or deletes the game master of a game that has not ended, the admin must assign a new game master. A disabled player's Empire stays in the game and counts as "no moves received" (NMR) every turn until the game master hands it to another user (UC-024).
- **Re-enabling.** A re-enabled account regains exactly the parts it had: its Empires and games it runs are unchanged.
- **Deleting.** An account that never had a part in any game (no Empire, never game master, no HallOfFameEntry) is deleted completely, with its waiting list entries, confirmation links and reset links. Any other account is anonymized: `anonymized_at` is set, `enabled` becomes false, username and email are replaced by placeholders derived from the id, the password is removed, and waiting list entries, confirmation and reset links are deleted. Its Empires, turn snapshots, orders, Galactic Media, messages and Hall of Fame entries stay and show the empire's ruler and empire names from the game; where a username would be shown, the report shows "former player". An anonymized account can never log in again and cannot be re-enabled.

## Entities

### Platform

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **User** (table `app_user`) | id, username, username_key (lower-case username; unique), password_hash, email (stored trimmed and lower-case; unique), role (USER \| ADMIN; exactly one ADMIN per installation; see [Roles and Game Membership](#roles-and-game-membership)), enabled (false until the email is confirmed, UC-028, or after the admin disabled the account), created_at, email_confirmed_at (nullable; set when the email is confirmed by a confirmation link, a password reset or because an operator configured it, UC-028/029/030; tells an account awaiting confirmation apart from a disabled one), signup_warning_sent_at (nullable; last warning about a sign-up with this email, UC-028 BR-12), anonymized_at (nullable; set when the admin deleted an account that had taken part in a game; password_hash is then null, UC-032) | Has many Empires (as player); may be game master of many Games; has many WaitingListEntries, EmailConfirmations and PasswordResets |
| **EmailConfirmation** | id, user_id, token_hash (SHA-256 of the link token; unique), created_at, expires_at (created_at + 24 h), used_at (nullable), invalidated_at (nullable; set when a newer link replaces it) | Belongs to User; deleted with it |
| **PasswordReset** | id, user_id, token_hash (SHA-256 of the link token; unique), created_at, expires_at (created_at + 1 h), used_at (nullable), invalidated_at (nullable; set when a newer link replaces it or the password is reset) | Belongs to User; deleted with it (UC-030) |
| **AppSetting** (table `app_setting`) | setting_key (PK), setting_value (text; booleans as `true`/`false`), updated_at, updated_by_user_id (nullable) | Optionally references the User who changed it |
| **WaitingListEntry** | id, user_id, list_type (NEW_GAME \| STANDBY), position, created_at, status (WAITING \| ASSIGNED \| DECLINED \| WITHDRAWN), turn_interval_wish (nullable, 1–28 days; NEW_GAME only, UC-010 BR-08), early_evaluation_wish (nullable boolean; NULL = no preference; NEW_GAME only) | Belongs to User; has many HomePlanetPreferences |
| **HomePlanetPreference** | id, waiting_list_entry_id, rank (1–8), planet_number (1–8) | Belongs to WaitingListEntry |
| **HallOfFameEntry** | id, user_id, game_id, final_rank, final_gnp, victory_type | Belongs to User and Game |

### Reference Data (same for every game)

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **PlanetTemplate** | number (1–40, PK), default_name, category (HOME \| ORIGIN_COLONY \| NEUTRAL), initial_owner_player_number (1–8 or NULL), initial_workforce, initial_production_rate, initial_pdu, initial_fighters, initial_transporters, map_x, map_y | Has many PlanetDistances |
| **PlanetDistance** | from_planet, to_planet, distance (0–3 = D … D+3); travel turns = distance + 1 (derived, not stored) | Belongs to two PlanetTemplates |
| **CargoType** | code (C0–C9), good (WORKFORCE \| PDU \| FP \| OP \| RP \| FUEL \| ORE \| RARE \| FY \| TY), quantity_per_ship | – |

Every planet also starts with 3 FP, 3 OP, 3 RP, 30 FUEL, 30 ORE, 30 RARE, 6 FY and 3 TY (§8). Home planets 1–8 start with PM% 150, all others with PM% 100 (§4.42).

### Galaxy Seed Data

Sources: `aoe-planetenentfernungen.pdf` ("Entfernungstabelle in D") for values and distances; `ashesmapgross.jpg` (galaxy map, 1000 × 722 px) for map positions. Planet 9's full name "Barnard's Arrow" is taken from the map; the table cuts it off as "Barnard's Ar". The data is stored as CSV for seeding:

- [`galaxy/planets.csv`](galaxy/planets.csv): 40 rows. Columns: number, name, category, initial_owner_player_number, workforce (A), home_defense (HD), production_rate (PR), fighters (FI), transporters (TR), pdu, map_x, map_y.
- [`galaxy/planet-distances.csv`](galaxy/planet-distances.csv): 1 560 rows (40 × 39, both directions). Columns: from_planet, to_planet, distance, turns.

**Map coordinates.** `map_x` and `map_y` are the pixel centres of the planet symbols on the 1000 × 722 px map (origin top-left, y downwards). They were read from a low-quality scan, so they may be off by a few pixels. Scale: about 137.6 px = 2 800 light-years = one distance step. The coordinates are **for display only**. Game rules always use the distance table. A check of 780 planet pairs shows that `min(3, ceil(euclid / 137.6) − 1)` reproduces the table for 765 of them. Of the 15 mismatches, 11 lie within 3 % of a step boundary, which is measurement noise. Four are genuine differences in the source, where the table differs from the drawn map:

| Pair | Table | Map |
|---|---|---|
| 27 Landfall – 36 Strife | 3 | 2 |
| 27 Landfall – 37 Potter's Bar | 3 | 2 |
| 27 Landfall – 40 Mike's Dream | 3 | 2 |
| 25 Murphy – 40 Mike's Dream | 2 | 3 |

The rulebook's D+3 cap explains why far-apart planets (geometrically 4–7 steps) are all listed as 3.

**Distance encoding.** The source table gives distances as 0–3, which mean D … D+3. A distance of 0 ("D") arrives next turn. So `turns = distance + 1`, and `PlanetDistance.turns` ranges from 1 to 4. A normal flight lasts `turns`; a retreat lasts `turns + 1` (§6.23, §6.32).

**Checked against the rulebook:**
- The distance matrix is symmetric.
- The HD column equals `int((A−1)/40)+1` for all 40 planets, so the HD formula in §4.44 is confirmed. HD can be derived instead of stored.
- A × PR matches §8: home planets 147.8–199.9; origin colonies 119–120; neutrals: 10 small (≤ 100), 12 medium, 2 large (> 200: Crossland 230, Einstein 275).
- Origin colony 9 + k belongs to player 1 + k: each origin colony is at distance 0 from its home planet.
- Neutral planets start with PDU = HD (§7.6). Planets 37–40 are the four young colonies (A 20, PR 0.5) from the background story.

| # | Name | Category | A | HD | PR | FI | TR | PDU |
|---|---|---|---|---|---|---|---|---|
| 1 | Earth | Home (P1) | 240 | 6 | 0.683 | 15 | 4 | 6 |
| 2 | Crab | Home (P2) | 240 | 6 | 0.666 | 15 | 3 | 6 |
| 3 | Eastside | Home (P3) | 240 | 6 | 0.833 | 15 | 10 | 6 |
| 4 | Nameless | Home (P4) | 240 | 6 | 0.650 | 15 | 3 | 6 |
| 5 | Lenin | Home (P5) | 240 | 6 | 0.616 | 15 | 1 | 6 |
| 6 | Shadow | Home (P6) | 240 | 6 | 0.700 | 15 | 5 | 6 |
| 7 | Sombrero | Home (P7) | 240 | 6 | 0.816 | 15 | 10 | 6 |
| 8 | Lone Star | Home (P8) | 240 | 6 | 0.716 | 15 | 5 | 6 |
| 9 | Barnard's Arrow | Colony (P1) | 240 | 6 | 0.500 | 10 | 9 | 7 |
| 10 | Outpost | Colony (P2) | 110 | 3 | 1.083 | 10 | 6 | 10 |
| 11 | Desert Rock | Colony (P3) | 180 | 5 | 0.666 | 10 | 7 | 6 |
| 12 | Mechanica | Colony (P4) | 80 | 2 | 1.500 | 10 | 5 | 11 |
| 13 | Last Hope | Colony (P5) | 205 | 6 | 0.583 | 10 | 1 | 12 |
| 14 | Wilderness | Colony (P6) | 90 | 3 | 1.333 | 10 | 6 | 8 |
| 15 | Tramp | Colony (P7) | 160 | 4 | 0.750 | 10 | 8 | 6 |
| 16 | New Nome | Colony (P8) | 120 | 3 | 1.000 | 10 | 5 | 9 |
| 17 | Kalgourlie | Neutral | 160 | 4 | 1.000 | 6 | 3 | 4 |
| 18 | Draken | Neutral | 180 | 5 | 0.833 | 6 | 3 | 5 |
| 19 | Rivet | Neutral | 220 | 6 | 0.666 | 6 | 3 | 6 |
| 20 | Crossland | Neutral | 230 | 6 | 1.000 | 6 | 3 | 6 |
| 21 | Beyond | Neutral | 80 | 2 | 0.666 | 6 | 1 | 2 |
| 22 | New Earth | Neutral | 110 | 3 | 1.000 | 6 | 2 | 3 |
| 23 | Scott's Home | Neutral | 150 | 4 | 0.833 | 6 | 3 | 4 |
| 24 | Newton | Neutral | 120 | 3 | 1.166 | 6 | 3 | 3 |
| 25 | Murphy | Neutral | 85 | 3 | 1.333 | 6 | 1 | 3 |
| 26 | Aitchison | Neutral | 100 | 3 | 0.583 | 6 | 2 | 3 |
| 27 | Landfall | Neutral | 90 | 3 | 1.083 | 6 | 1 | 3 |
| 28 | Atlas | Neutral | 80 | 2 | 0.833 | 6 | 1 | 2 |
| 29 | New Mecca | Neutral | 80 | 2 | 1.000 | 6 | 1 | 2 |
| 30 | Evergreen | Neutral | 110 | 3 | 1.166 | 6 | 2 | 3 |
| 31 | New Jerusalem | Neutral | 100 | 3 | 0.916 | 6 | 2 | 3 |
| 32 | Lesser Evil | Neutral | 160 | 4 | 1.083 | 6 | 3 | 4 |
| 33 | Lermontov | Neutral | 90 | 3 | 1.250 | 6 | 1 | 3 |
| 34 | Einstein | Neutral | 220 | 6 | 1.250 | 6 | 3 | 6 |
| 35 | Dunroamin | Neutral | 180 | 5 | 0.750 | 6 | 3 | 5 |
| 36 | Strife | Neutral | 140 | 4 | 1.166 | 6 | 3 | 4 |
| 37 | Potter's Bar | Neutral | 20 | 1 | 0.500 | 2 | 0 | 1 |
| 38 | Kaironow | Neutral | 20 | 1 | 0.500 | 2 | 0 | 1 |
| 39 | Stormbringer | Neutral | 20 | 1 | 0.500 | 2 | 0 | 1 |
| 40 | Mike's Dream | Neutral | 20 | 1 | 0.500 | 2 | 0 | 1 |

### Game and Turns

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **Game** | id, game_number (unique, sequential), name, status (SETUP \| ACTIVE \| ENDED; created in SETUP by the admin), game_master_user_id (never NULL; assigned and replaced by the admin; never the admin and never a user with an Empire in this game), current_turn_number, planned_turn_count (secret), created_at, started_at, ended_at, end_reason (TURN_LIMIT \| PLANET_VICTORY \| MAJORITY_ABORT \| GM_ABORT), end_message (nullable, up to 500 characters; the game master's reason when they ended the game, UC-003, shown beside the reports), winner_empire_id, neutral_strategy (strategy key or RANDOM; default CLASSIC), turn_interval_days (1–28; days from the end of an evaluation to the next deadline, UC-011 BR-13), early_evaluation (boolean; evaluate one hour after the last change once all orders are in, UC-020 AF-2), random_seed | Has 8 Empires; has many Turns; belongs to User (its game master) |
| **Turn** (table `game_turn`) | id, game_id, turn_number (0 = start setup), deadline (ZAT), status (OPEN \| EVALUATING \| EVALUATED \| CLOSED, the last when the GM ended the game, UC-003), opened_at, evaluated_at, random_seed, evaluation_failed_at and evaluation_error (nullable; the last evaluation failed and was rolled back, the order sheets stay locked until the GM retries, UC-021 AF-1), neutral_notes (UC-027: for the GM only; neutral fleet launches and warnings about strategy plans, one per line) | Belongs to Game; has many OrderSheets and snapshots |
| **RuleVariant** | id, game_id, key, value, decided_in_turn | Belongs to Game (results of votes on deviations from the official rules, §3.2, §6.3) |

### Empires and Diplomacy

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **Empire** | id, game_id, player_number (1–8), user_id (NULL while vacant; never the game's game master; a user holds at most one Empire per game), status (ACTIVE \| ELIMINATED \| RESIGNED \| VACANT), consecutive_nmr, joined_at, offered_entry_id (VACANT seat offered to this stand-by WaitingListEntry, UC-024; unique), offered_at, bot_type (key of the bot type playing the seat, UC-034; NULL for a human seat; a bot seat has no user_id) | Belongs to Game and User; has many EmpireTurnStates, OrderSheets, SeatDepartures |
| **SeatDeparture** | id, empire_id, user_id, reason (LEFT \| REMOVED), departed_at | Belongs to Empire and User (UC-024: who gave up or lost a seat; never offered a seat in that game again) |
| **EmpireTurnState** | id, empire_id, turn_id, ruler_name, empire_name, home_planet_number, political_points, fighter_morale (50–150), transporter_morale (50–150) | Belongs to Empire and Turn |
| **PoliticalRelation** | id, game_id, turn_id, from_empire_id, to_empire_id, declared_value (0–2) | Belongs to Game and Turn. Effective PV = `min(declared(a→b), declared(b→a))` (§6.31) |

### Planets, Fleets and Cargo

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **PlanetTurnState** | id, game_id, turn_id, planet_number, owner_empire_id (NULL = neutral), name, workforce, production_rate, morale, pdu, fuel_plants, ore_plants, rare_plants, fighter_yards, transporter_yards, fuel, ore, rare, gip_high_water, neutral_strategy (strategy key, only while owner is NULL), *gip (cached)*, *home_defense (cached)* | Belongs to Game, Turn, PlanetTemplate, Empire (owner) |
| **Fleet** | id, game_id, turn_id, owner_empire_id (NULL = neutral), fighters, transporters, origin_planet, destination_planet, turns_remaining (0 = in orbit "I", 1 = "D", … 4 = "D+3"), is_retreat | Belongs to Game, Turn, Empire. One row per (owner, destination, turns_remaining) per turn |
| **CargoShipment** | id, game_id, turn_id, cargo_type (C0–C9), ship_count, origin_planet, destination_planet, turns_remaining (0 = waiting "D+0") | Belongs to Game and Turn. **No owner** — cargo is neutral in flight (§6.35) |

### Orders (Befehlsblatt)

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **OrderSheet** | id, empire_id, turn_id, status (DRAFT \| SUBMITTED \| PROCESSED), submitted_at (last submission or change), game_length_vote (10–30, first turn only) | Belongs to Empire and Turn (unique per pair); has many order rows below. Editable in DRAFT and SUBMITTED until the deadline; SUBMITTED can go back to DRAFT (withdraw); locked when evaluation starts |
| **ProductionOrder** | id, order_sheet_id, planet_number, pdu, fuel_plants, ore_plants, rare_plants, fighter_yards, transporter_yards, fighters, transporters | Belongs to OrderSheet |
| **FlightOrder** | id, order_sheet_id, origin_planet, destination_planet, fighters, transporters | Belongs to OrderSheet. Also covers stray units over foreign planets (§6.36) |
| **CargoOrder** | id, order_sheet_id, origin_planet, cargo_type, ship_count, destination_planet | Belongs to OrderSheet (notation `37/C2/3/25`, §6.35) |
| **RelationOrder** | id, order_sheet_id, target_empire_id, new_value (0–2) | Belongs to OrderSheet |
| **HomePlanetOrder** | id, order_sheet_id, planet_number | Belongs to OrderSheet (0..1 per sheet) |
| **RenameOrder** | id, order_sheet_id, target (RULER \| EMPIRE \| PLANET), planet_number, new_name (≤ 30 chars), rejected (UC-025 AF-2: the game master refused the name; not applied) | Belongs to OrderSheet |
| **PoliticalPointsOrder** | id, order_sheet_id, action (SPY \| RESEARCH_PR \| RESEARCH_FM \| RESEARCH_TM), planet_number, points | Belongs to OrderSheet |
| **VoteBallot** | id, order_sheet_id, vote_id, value | Belongs to OrderSheet and Vote |

### Communication

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **NewsItem** (Galactic Media) | id, game_id, turn_id, source (SYSTEM \| GAME_MASTER \| PLAYER), category (REVOLT \| REVOLUTION \| OWNERSHIP_CHANGE \| SHORTAGE \| NMR \| PLAYER_CHANGE \| ELIMINATION \| VOTE \| EDITORIAL \| SCHEDULE \| GAME_END \| PRESS), author_empire_id (hidden from players), signature, body (player press ≤ 8 lines), recipient_empire_id (NULL = all), review_status (PENDING \| PUBLISHED \| REJECTED), rejection_reason | Belongs to Game and Turn |
| **SecretMessage** | id, game_id, turn_id, sender_empire_id, recipient_empire_id, text, is_express, show_sender, delivered_at | Belongs to Game, Turn and two Empires |
| **Vote** | id, game_id, opened_in_turn, type (GAME_LENGTH \| EXTENSION \| ABORT \| RULE_QUESTION), question, min_value, max_value, status (OPEN \| CLOSED), result | Belongs to Game; has many VoteBallots |

### Evaluation Results

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|
| **CombatReport** | id, game_id, turn_id, planet_number, owner_empire_id, pdu, attack_strength (AS), attacking_fighters (AF), defense_strength (DS), defending_fighters (DF), superiority (AD), landing_attack_strength, landing_defense_strength, pdu_lost, new_owner_empire_id, new_planet_name, outcome (HELD / CONQUERED / BROKE_AWAY) | Belongs to Game and Turn; has many CombatParticipants |
| **CombatParticipant** | id, combat_report_id, empire_id (NULL = neutral), stance (ATTACKS \| NEUTRAL \| DEFENDS), fighters, transporters, fighters_lost, transporters_lost, fled_to_home_planet | Belongs to CombatReport |
| **SpyReport** | id, game_id, turn_id, empire_id, planet_number, snapshot_planet_turn_state_id | Belongs to Empire; points to the planet snapshot of the previous turn |
| **GnpEntry** | id, game_id, turn_id, empire_id, planets, fuel_plants, ore_plants, rare_plants, fighter_yards, transporter_yards, pdu, stock_piles, fighters, transporters, gip, political_points, 12 × rank_…, gnp (average rank), position | Belongs to Game, Turn, Empire |

## Derived Values

| Value | Formula | Source |
|---|---|---|
| HD | `int((A - 1) / 40) + 1` | §4.44 |
| SP | `FUEL + ORE + RARE` | §4.41 |
| GIP | `FP + OP + RP + int(A × PR / 20) + int(SP / 10)` | §4.41 |
| GIP levels | `L40(g) = ceil(g / 40) − 1` and `L200(g) = ceil(g / 200) − 1`: the number of multiples of 40 / 200 that g is strictly above ("steigt über") | §4.41 |
| A / PR growth | `A += max(0, L40(GIP) − L40(gip_high_water))`; `PR += 0.016 × max(0, L200(GIP) − L200(gip_high_water))`; then `gip_high_water = max(gip_high_water, GIP)` | §4.41 |
| Factory output per turn | `int(plants × PR)`, capped at storage `plants × 10` | §4.45 |
| Effective PV | `min(declared(a→b), declared(b→a))`; PV to self = 1; PV to neutral = 0 | §4.3, §6.31 |
| PP change per turn | `+1` per effective PV = 2, `−1` per effective PV = 0 | §6.34 |
| Fleet reporting threshold | `2 × turn number + 10` fighters (summed) | §4.9 |
| GNP | average of the 12 category ranks (ties share a rank) | §4.5 |

### GIP High-Water Mark

GIP goes down when ships are built from stock or when goods, factories or workforce are shipped away by cargo (§4.41, §6.35). A and PR must not grow again when GIP climbs back to a level it has already reached, or a player could farm growth by building ships every turn. So each planet stores `gip_high_water`, the highest GIP it has ever had:

- Turn 0 (UC-011): `gip_high_water` = the planet's starting GIP. Example: Earth = 9 plants + int(240 × 0.683 / 20) + int(90 / 10) = 9 + 8 + 9 = 26.
- Each turn (UC-021 step 7): GIP is computed after output. A and PR grow once for every multiple of 40 / 200 that GIP passes **above the high-water mark**. Several multiples in one turn count several times. Then the mark is raised to the new GIP if that is higher.
- The mark belongs to the planet, not to the owner, so it stays unchanged on conquest, revolution and revolt.
- PR never decreases. A decreases only when workforce is shipped away by C0 cargo; the mark is not lowered then.

## Game Constants

| Item | Workforce (A) | FUEL | ORE | RARE | Yard |
|---|---|---|---|---|---|
| PDU | 15 | – | – | – | – |
| FP | 5 | – | – | – | – |
| OP | 4 | – | – | – | – |
| RP | 10 | – | – | – | – |
| FY | 15 | – | – | – | – |
| TY | 20 | – | – | – | – |
| FI | 10 | 1 | 1 | 3 | 1 FY (1 ship per yard per turn) |
| TR | 20 | 2 | 3 | 1 | 1 TY (1 ship per yard per turn) |

| Cargo type | Load per ship | Cargo type | Load per ship |
|---|---|---|---|
| C0 | 8 A | C5 | 40 FUEL |
| C1 | 1 PDU | C6 | 50 ORE |
| C2 | 4 FP | C7 | 20 RARE |
| C3 | 5 OP | C8 | 1 FY |
| C4 | 2 RP | C9 | 1 TY |

**Neutral strategies** are code components identified by a key (CLASSIC, DEFENSIVE, AGGRESSIVE, CHAOTIC, …), not a database table; `Game.neutral_strategy` and `PlanetTurnState.neutral_strategy` store the key. Neutral fleets always use FM% = TM% = 100.

Other constants: 8 empires, 40 planets, PM% +10 per turn up to 250 and 50 after a conquest or revolution; FM% and TM% range from 50 to 150; spying costs 7 PP; PR research adds 0.016 per PP at a 50 % chance; FM% / TM% research adds 1 point per PP at a 50 % chance (max 150); game length is voted between 10 and 30 turns, and no extension can go past 30; names have at most 30 characters; player press has at most 8 lines per turn; 1 escort FI is assigned for every 5 TR or part of 5.

## Relationships Summary

```
User ──< WaitingListEntry ──< HomePlanetPreference
User ──< EmailConfirmation
User (game master) ──< Game
Game ──< Turn
Game ──< Empire >── User (player)
Game ──< Vote ──< VoteBallot
Turn ──< PlanetTurnState >── PlanetTemplate
Turn ──< EmpireTurnState >── Empire
Turn ──< PoliticalRelation (Empire → Empire)
Turn ──< Fleet >── Empire (nullable)
Turn ──< CargoShipment
Turn ──< OrderSheet >── Empire
          OrderSheet ──< ProductionOrder | FlightOrder | CargoOrder | RelationOrder
                       | HomePlanetOrder | RenameOrder | PoliticalPointsOrder | VoteBallot
Turn ──< NewsItem, SecretMessage, CombatReport ──< CombatParticipant, SpyReport, GnpEntry
PlanetTemplate ──< PlanetDistance
```

## Mapping from the Earlier Model

| Earlier | New |
|---|---|
| Round | Game |
| Round.status PENDING / ACTIVE / ENDED | Game.status SETUP / ACTIVE / ENDED |
| PlayerRoundState | Empire |
| PlayerRoundState.turn_number | Game.current_turn_number (all empires share the turn) |
| TurnData + game_data_json | OrderSheet + typed order rows |

## Open Questions (not answered by the rulebook)

1. *(Resolved: planet table, distances and map coordinates. See [Galaxy Seed Data](#galaxy-seed-data).)*
2. *(Resolved: GIP growth is measured against the planet's GIP high-water mark. See below.)*
3. *(Resolved: morale research gives +1 point of FM% / TM% per PP, with a 50 % chance per PP, capped at 150. The rulebook's "0,01" is read as 0.01 of the morale factor, i.e. 1 percentage point.)*
4. *(Resolved: landing losses use only the two formulas of §6.24, TR lost per attacker and PDU destroyed per attacker. Defenders lose nothing else: no FI, no other facilities, no goods. See UC-022 BR-09.)*
5. *(Resolved: neutral planets follow a strategy that the GM selects per game: CLASSIC, DEFENSIVE, AGGRESSIVE, CHAOTIC, or RANDOM per planet. See UC-026 and UC-027.)*
6. *(Resolved: out of scope. Player accounts, turn fees, payment bonuses, withholding reports for unpaid fees and postage for express messages (§1.4, §1.5, §5.2) are not modelled; see project context.)*
7. *(Resolved: orders may be revised or withdrawn until the deadline; the last saved version counts. See UC-006.)*
