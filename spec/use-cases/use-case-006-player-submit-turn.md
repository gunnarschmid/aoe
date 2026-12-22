# UC-006: Player Submits a Turn

> A player submits their next turn data within an active round.

---

**Goal:** As a player, I want to submit my turn data so that my moves and decisions are recorded for this round.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Player (authenticated user with PLAYER role)

---

## Preconditions

- User is authenticated and has the PLAYER role.
- Player has joined the round (PlayerRoundState exists).
- Round status is ACTIVE.
- Player is viewing the round's game data or submit turn form.

---

## Trigger

Player fills out the turn submission form and clicks "Submit Turn."

---

## Main Flow

1. System displays a form for the player to enter their turn data (e.g., unit movements, resource allocation, strategic decisions).
2. Actor enters their turn data into the form.
3. Actor clicks "Submit Turn."
4. System validates the turn data according to game rules (e.g., required fields, valid values).
5. System creates a TurnData record with the submission, turn_number, and submission_time.
6. System updates PlayerRoundState.turn_number to the next turn (turn_number + 1).
7. System updates PlayerRoundState.last_turn_submitted_at timestamp.
8. System displays a success message: "Turn submitted successfully."
9. System refreshes the game data view to show the updated turn information.

---

## Alternative Flows

### AF-1: Validation Error

**Branches from:** Main Flow step 4
**Condition:** Turn data fails validation (missing required fields, invalid values, etc.).

1. System displays error messages indicating which fields are invalid.
2. Actor corrects the input and retries.
3. Returns to Main Flow step 3.

### AF-2: Round No Longer Active

**Branches from:** Main Flow step 4
**Condition:** Round status has changed to ENDED.

1. System displays an error message: "This round is no longer active. Turns cannot be submitted."
2. Use case ends without persisting the turn.

### AF-3: Player Not in Round

**Branches from:** Main Flow step 4
**Condition:** PlayerRoundState does not exist for this player and round (unexpected error).

1. System displays an error message: "You are not a participant in this round."
2. Use case ends.

### AF-4: Database Error

**Branches from:** Main Flow step 5
**Condition:** System fails to persist the TurnData or update PlayerRoundState.

1. System displays an error message: "Failed to submit turn. Please try again."
2. Use case ends without modifying player state.

---

## Postconditions

- **On success:** TurnData is created with the submitted data; PlayerRoundState.turn_number is incremented; last_turn_submitted_at is updated; player sees success confirmation.
- **On failure:** No TurnData is created; PlayerRoundState remains unchanged; user sees an error message.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Turns can only be submitted if the round status is ACTIVE. |
| BR-02 | Turn data is validated before being persisted. |
| BR-03 | Submitted turn data is immutable; no edits are allowed after submission. |
| BR-04 | Each turn is assigned a sequential turn_number within the player's round participation. |
| BR-05 | submission_time is recorded as the server timestamp when the turn is accepted. |
| BR-06 | Player can submit multiple turns within the same round. |

---

## Tests

- [ ] Main Flow covered (steps 1–9)
- [ ] AF-1 (validation error) covered
- [ ] AF-2 (round no longer active) covered
- [ ] AF-3 (player not in round) covered
- [ ] AF-4 (database error) covered
- [ ] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06 covered

---

## UI Surface

- **Turn Submission Form:** Accessible to players in ACTIVE rounds. Contains game data input fields (details depend on game rules) and "Submit Turn" and "Cancel" buttons.
- **Success Message:** Confirmation that the turn was submitted, displayed prominently.
- **Updated Game Data View:** After submission, the game data view refreshes to show the new turn number and latest submission timestamp.

| Page | Access |
|------|--------|
| Turn Submission Form | Authenticated Player (round must be ACTIVE) |
| Game Data View | Authenticated Player (own data only) |
