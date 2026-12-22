# UC-004: Player Joins a Round

> A player joins an active game round.

---

**Goal:** As a player, I want to join an active game round so that I can participate and play.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Player (authenticated user with PLAYER role)

---

## Preconditions

- User is authenticated and has the PLAYER role.
- A round with status ACTIVE exists.
- Player is not already a participant in this round.

---

## Trigger

Player navigates to the available rounds list, finds an ACTIVE round, and clicks "Join Round."

---

## Main Flow

1. System displays a list of ACTIVE rounds available to join.
2. Actor selects a round and clicks "Join."
3. System creates a PlayerRoundState record linking the player to the round.
4. System records the joined_at timestamp and initializes turn_number to 1.
5. System displays a success message: "You have joined the round."
6. System redirects the player to the round view where they can see game state and submit turns.

---

## Alternative Flows

### AF-1: Player Already in Round

**Branches from:** Main Flow step 3
**Condition:** A PlayerRoundState already exists for this player and round combination.

1. System displays an error message: "You are already a participant in this round."
2. Use case ends without creating a duplicate record.

### AF-2: Round No Longer Active

**Branches from:** Main Flow step 2
**Condition:** Round status has changed to ENDED between when the list was displayed and when the player clicked "Join."

1. System displays an error message: "This round is no longer active and cannot be joined."
2. Use case ends.

### AF-3: Database Error

**Branches from:** Main Flow step 3
**Condition:** System fails to persist the PlayerRoundState.

1. System displays an error message: "Failed to join round. Please try again."
2. Use case ends without creating a record.

---

## Postconditions

- **On success:** PlayerRoundState is created; player can see the round's game state and submit turns.
- **On failure:** No PlayerRoundState is created; player remains on the available rounds list or is notified of the error.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only players with PLAYER role can join rounds (not admins, unless they also have PLAYER role). |
| BR-02 | Players can only join ACTIVE rounds. |
| BR-03 | A player can join a round only once (no duplicate participation). |
| BR-04 | Each player starts with turn_number = 1 when joining. |
| BR-05 | joined_at is recorded at the time the player joins. |

---

## Tests

- [ ] Main Flow covered (steps 1–6)
- [ ] AF-1 (already in round) covered
- [ ] AF-2 (round no longer active) covered
- [ ] AF-3 (database error) covered
- [ ] BR-01, BR-02, BR-03, BR-04, BR-05 covered

---

## UI Surface

- **Available Rounds List:** Displays all ACTIVE rounds with a "Join" button for each. Accessible to authenticated players.
- **Round View:** After joining, displays the round details, game state, and a "Submit Turn" button.

| Page | Access |
|------|--------|
| Available Rounds | Authenticated Player |
| Round View | Authenticated Player (after joining) |
