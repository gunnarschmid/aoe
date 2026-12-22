# UC-003: Game Master Ends a Game Manually

> The GM ends a running game before a regular end condition is reached. Regular endings (turn limit, planet victory, majority vote) happen automatically in [UC-023](use-case-023-system-score-and-end-game.md).

---

**Goal:** As a game master, I want to end a game manually so that a game that cannot continue is closed and no more orders can be submitted.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master of the game

---

## Preconditions

- User is the game master of the game (Game.game_master_user_id).
- User is the GM of the game.
- Game status is ACTIVE and no evaluation is running.

---

## Trigger

GM clicks "End game" on the game administration page.

---

## Main Flow

1. System shows a confirmation dialog with two choices:
   - **End with result:** the GNP leader of the last evaluated turn wins, and the result goes into the Hall of Fame.
   - **Cancel game:** no winner and no Hall of Fame entries.
2. Actor picks a choice, enters a reason and confirms.
3. System sets the Game to ENDED with ended_at and end_reason GM_ABORT; for "End with result" it also sets winner_empire_id.
4. System closes the OPEN turn without evaluating it and locks all of its order sheets.
5. System publishes a Galactic Media item with the reason and, for "End with result", the final standings.
6. For "End with result", System creates a HallOfFameEntry for each player, as in UC-023 AF-4.
7. System shows the game page in its ended state.

---

## Alternative Flows

### AF-1: Actor cancels

**Branches from:** Main Flow step 2
**Condition:** Actor clicks "Back" in the dialog.

1. System closes the dialog.
2. Use case ends without changes.

### AF-2: Game already ended

**Branches from:** Main Flow step 1
**Condition:** Game status is ENDED.

1. System shows "This game has already ended."
2. Use case ends.

### AF-3: Permission denied

**Branches from:** Main Flow step 1
**Condition:** User is not the GM of the game.

1. System shows "You do not have permission to end this game."
2. Use case ends.

### AF-4: Evaluation running

**Branches from:** Main Flow step 1
**Condition:** The current Turn is EVALUATING.

1. System shows "Wait until the evaluation has finished."
2. Use case ends.

### AF-5: Database error

**Branches from:** Main Flow step 3
**Condition:** The change cannot be stored.

1. System shows "Failed to end the game. Please try again."
2. Use case ends; the game stays ACTIVE.

---

## Postconditions

- **On success:** Game is ENDED with end_reason GM_ABORT; no more orders can be submitted; players can still read all reports.
- **On failure:** Game stays ACTIVE.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only the game's own GM can end it manually. |
| BR-02 | Only an ACTIVE game can be ended, and not while a turn is being evaluated. |
| BR-03 | Ending a game prevents any further order submission (UC-006 BR-01). |
| BR-04 | The open turn is not evaluated; the last evaluated turn is final. |
| BR-05 | Ended games stay readable for their players and the GM. |

---

## Tests

- [ ] Main Flow covered (steps 1–7), both choices
- [ ] AF-1 … AF-5 covered
- [ ] BR-01 … BR-05 covered

---

## UI Surface

- **Game administration page:** "End game" button, visible only to the game's GM while the game is ACTIVE.
- **Confirmation dialog:** choice between "End with result" and "Cancel game", plus a reason field.

| Page | Access |
|------|--------|
| Game administration | Game master of the game |
