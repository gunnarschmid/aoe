# UC-008: Player Accesses Games via REST API

> An external client (e.g. a mobile app) reads a player's games and turn reports and edits and submits orders through the REST API. It offers the same functionality as the web UI (UC-005, UC-006, UC-012 to UC-019).

---

**Goal:** As an external application, I want to call the REST API to read a player's games and reports and to manage their orders so that I can offer an alternative to the web UI.

**Status:** On hold (2026-12-23: postponed, to be done later)
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** External application (mobile app, desktop client, etc.)
- **Secondary actor:** REST API server

---

## Preconditions

- The player has valid credentials and the client holds a valid token (`/api/auth/login`).

---

## Trigger

The client sends an HTTP request to an API endpoint.

---

## Main Flow — Read Games and Reports

1. Client sends `GET /api/games`.
2. System validates the token.
3. System returns 200 with the player's games, with the same fields as the dashboard (UC-005 step 2).
4. Client sends `GET /api/games/{gameId}/turns/{turnNumber}/report` (or `…/turns/latest/report`).
5. System returns 200 with the turn report of the player's empire: PV overview, planets, GNP table, fleets, status, combat reports, ally, spy and message sections, and the Galactic Media (UC-012).

---

## Main Flow — Edit and Submit Orders

1. Client sends `GET /api/games/{gameId}/orders` for the current turn.
2. System returns 200 with the order sheet (created as DRAFT if none exists) and computed warnings.
3. Client sends `PUT /api/games/{gameId}/orders` with the complete order sheet: production, flights, cargo, relations, home planet, renames, PP spending, press, messages and votes.
4. System validates and stores it (UC-013 to UC-019) and returns 200 with the stored sheet and warnings.
5. Client sends `POST /api/games/{gameId}/orders/submit`.
6. System submits the sheet (UC-006) and returns 200 with status SUBMITTED and submitted_at.

---

## Alternative Flows

### AF-1: Missing or invalid token

**Branches from:** step 2 of either flow
**Condition:** Token is missing, invalid or expired.

1. System returns 401 Unauthorized.

### AF-2: Not a ruler in this game

**Branches from:** any request with `{gameId}`
**Condition:** The player has no Empire in the game.

1. System returns 403 Forbidden: "You are not a ruler in this game."

### AF-3: Game or turn not found

**Branches from:** any request with `{gameId}` or `{turnNumber}`
**Condition:** The ID does not exist, or the turn is not evaluated yet.

1. System returns 404 Not Found.

### AF-4: Validation error

**Branches from:** Orders flow step 4 or 6
**Condition:** The sheet has blocking errors (UC-006 AF-1).

1. System returns 400 Bad Request with one error per field (section, row, field, message).

### AF-5: Deadline passed or game not active

**Branches from:** Orders flow steps 3–6
**Condition:** The turn is no longer OPEN, the deadline has passed, or the game is ENDED.

1. System returns 409 Conflict: "Orders for turn (n) can no longer be changed."

### AF-6: Withdraw submission

**Branches from:** after Orders flow step 6
**Condition:** Client sends `DELETE /api/games/{gameId}/orders/submit` before the deadline.

1. System sets the sheet back to DRAFT (UC-006 AF-3) and returns 200.

---

## Postconditions

- **On success (read):** The client has the player's games or the requested report.
- **On success (orders):** The order sheet is stored or submitted exactly as through the web UI.
- **On failure:** The client gets an error code (400, 401, 403, 404, 409) with details; nothing is changed.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | All endpoints except login require authentication. |
| BR-02 | A player can only access their own empires' data; the API never returns other players' identities. |
| BR-03 | Orders sent through the API follow exactly the same validation and deadline rules as the web UI. |
| BR-04 | `PUT …/orders` replaces the whole draft; partial updates are not supported. |
| BR-05 | All requests and responses are JSON. |

---

## Tests

- [ ] Main Flow (Read) covered
- [ ] Main Flow (Orders) covered
- [ ] AF-1 … AF-6 covered
- [ ] BR-01 … BR-05 covered

---

## API Endpoints

| Method | Endpoint | Purpose | Auth |
|--------|----------|---------|------|
| POST | `/api/auth/login` | Authenticate and receive a token | Not required |
| POST | `/api/auth/logout` | Invalidate the token | Required |
| GET | `/api/games` | The player's games (dashboard data) | Required |
| GET | `/api/games/{gameId}` | One game: header data, current turn, deadline | Required |
| GET | `/api/games/{gameId}/turns/{turnNumber}/report` | Turn report of the player's empire (`latest` allowed) | Required |
| GET | `/api/games/{gameId}/orders` | Order sheet of the current turn | Required |
| PUT | `/api/games/{gameId}/orders` | Replace the order sheet of the current turn | Required |
| POST | `/api/games/{gameId}/orders/submit` | Submit the order sheet | Required |
| DELETE | `/api/games/{gameId}/orders/submit` | Withdraw the submission | Required |
| GET | `/api/galaxy` | Reference data: planets, distances, map coordinates | Required |

---

## UI Surface

No UI of its own; it is used by external applications. The API is documented as an OpenAPI specification.
