# UC-008: Player Accesses Game Data via REST API

> A player retrieves their game data and submits turns using the REST API.

---

**Goal:** As an external application (e.g., mobile app), I want to call the REST API to access player game data and submit turns so that I can provide an alternative interface to the web UI.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** External application (mobile app, desktop client, etc.)
- **Secondary actor:** REST API server

---

## Preconditions

- Player has valid authentication credentials (username/password or API token).
- Player has joined at least one round.
- API endpoints are accessible and functional.

---

## Trigger

External application makes an HTTP request to a REST API endpoint to retrieve or submit game data.

---

## Main Flow — Retrieve Player Data

1. External app sends a GET request to `/api/player/rounds` with authentication headers.
2. System validates the authentication token.
3. System queries the database for all PlayerRoundState records for the authenticated player.
4. System retrieves the latest TurnData for each round.
5. System serializes the data to JSON and returns a 200 OK response with the player's rounds and game data.

---

## Main Flow — Submit Turn

1. External app sends a POST request to `/api/player/rounds/{roundId}/submit-turn` with turn data in JSON body and authentication headers.
2. System validates the authentication token.
3. System verifies that the round is ACTIVE and the player is a participant.
4. System validates the turn data.
5. System creates a TurnData record and updates PlayerRoundState.
6. System returns a 200 OK response with the updated PlayerRoundState and confirmation of turn submission.

---

## Alternative Flows

### AF-1: Invalid or Missing Authentication

**Branches from:** Main Flow step 2 (both flows)
**Condition:** Authentication token is missing, invalid, or expired.

1. System returns a 401 Unauthorized response with an error message.
2. External app must re-authenticate or request a new token.

### AF-2: Player Not in Round

**Branches from:** Main Flow — Submit Turn, step 3
**Condition:** Player has not joined the specified round.

1. System returns a 403 Forbidden response with an error message: "You are not a participant in this round."

### AF-3: Round Not Active

**Branches from:** Main Flow — Submit Turn, step 3
**Condition:** Round status is ENDED.

1. System returns a 400 Bad Request response with an error message: "This round is not active."

### AF-4: Validation Error

**Branches from:** Main Flow — Submit Turn, step 4
**Condition:** Turn data fails validation.

1. System returns a 400 Bad Request response with detailed validation error messages.

### AF-5: Round Not Found

**Branches from:** Main Flow — Submit Turn, step 3
**Condition:** Round ID does not exist.

1. System returns a 404 Not Found response.

---

## Postconditions

- **On success (retrieve):** External app receives a 200 response with JSON containing all player rounds and latest game data.
- **On success (submit):** External app receives a 200 response with updated PlayerRoundState and TurnData confirmation.
- **On failure:** External app receives an appropriate HTTP error code (400, 401, 403, 404) with error details.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | All REST API endpoints require authentication. |
| BR-02 | Players can only access their own data via the API. |
| BR-03 | Turn data submitted via API follows the same validation rules as the web UI. |
| BR-04 | Successful turn submission returns the updated turn number and submission timestamp. |
| BR-05 | API responses are in JSON format. |

---

## Tests

- [ ] Main Flow (Retrieve) covered
- [ ] Main Flow (Submit Turn) covered
- [ ] AF-1 (invalid authentication) covered
- [ ] AF-2 (player not in round) covered
- [ ] AF-3 (round not active) covered
- [ ] AF-4 (validation error) covered
- [ ] AF-5 (round not found) covered
- [ ] BR-01, BR-02, BR-03, BR-04, BR-05 covered

---

## API Endpoints

| Method | Endpoint | Purpose | Auth |
|--------|----------|---------|------|
| GET | `/api/player/rounds` | Retrieve all rounds joined by authenticated player | Required |
| GET | `/api/player/rounds/{roundId}` | Retrieve game data for a specific round | Required |
| POST | `/api/player/rounds/{roundId}/submit-turn` | Submit a turn for a round | Required |
| POST | `/api/auth/login` | Authenticate and receive token | Not required |
| POST | `/api/auth/logout` | Invalidate authentication token | Required |

---

## UI Surface

This use case does not directly involve UI; it is consumed by external applications. However, documentation should be provided in the form of OpenAPI/Swagger specifications for the REST API.
