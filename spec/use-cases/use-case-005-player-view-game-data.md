# UC-005: Player Views Their Game Data

> A player views their game state and history within a round.

---

**Goal:** As a player, I want to view my game data and turn history so that I can understand my current state and what happened in previous turns.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Player (authenticated user with PLAYER role)

---

## Preconditions

- User is authenticated and has the PLAYER role.
- Player has joined at least one ACTIVE round (PlayerRoundState exists).
- User is viewing their own player dashboard or a specific round view.

---

## Trigger

Player navigates to their dashboard or selects a round they have joined.

---

## Main Flow

1. System queries the database for all PlayerRoundState records for the current player.
2. System retrieves the most recent TurnData for each round.
3. System displays a list of rounds the player is participating in, showing round name, status, current turn number, and last submission time.
4. Actor clicks on a specific round to view detailed game data.
5. System retrieves all TurnData records for that PlayerRoundState.
6. System displays the player's game state (from the latest TurnData) and a history of previous turns.

---

## Alternative Flows

### AF-1: Player Has No Joined Rounds

**Branches from:** Main Flow step 1
**Condition:** No PlayerRoundState records exist for the player.

1. System displays an empty state message: "You have not joined any rounds yet. Browse available rounds to join one."
2. Use case ends.

### AF-2: Round Has No Turn Data

**Branches from:** Main Flow step 5
**Condition:** PlayerRoundState exists but no TurnData has been submitted yet.

1. System displays a message: "No turns have been submitted yet."
2. System shows only the initial game state (empty or default state).
3. Use case continues.

### AF-3: Permission Denied

**Branches from:** Main Flow step 4
**Condition:** Player attempts to view another player's game data for the same round.

1. System displays an error message: "You do not have permission to view this data."
2. Use case ends.

### AF-4: Round Not Found

**Branches from:** Main Flow step 4
**Condition:** Round ID or PlayerRoundState ID is invalid.

1. System displays an error message: "Round not found."
2. Use case ends.

---

## Postconditions

- **On success:** Player sees their game data, turn history, and current state for the selected round.
- **On failure:** Player remains on the dashboard or is shown an error message.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Players can only view their own game data, not other players'. |
| BR-02 | Turn history is displayed in chronological order (oldest to newest). |
| BR-03 | Current turn number and last submission timestamp are always displayed. |
| BR-04 | Game data is stored as JSON in TurnData and displayed to the player. |

---

## Tests

- [ ] Main Flow covered (steps 1–6)
- [ ] AF-1 (no joined rounds) covered
- [ ] AF-2 (no turn data yet) covered
- [ ] AF-3 (permission denied) covered
- [ ] AF-4 (round not found) covered
- [ ] BR-01, BR-02, BR-03, BR-04 covered

---

## UI Surface

- **Player Dashboard:** Lists all rounds the player has joined, with round name, status, current turn, and last submission time. Each round is clickable.
- **Round Game Data View:** Displays the current game state (from latest TurnData) and a list/timeline of previous turn submissions with timestamps and details.

| Page | Access |
|------|--------|
| Player Dashboard | Authenticated Player |
| Round Game Data | Authenticated Player (own data only) |
