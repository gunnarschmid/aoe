# UC-003: Game Master Ends a Game Manually

> The GM ends a running game before a regular end condition is reached. Regular endings (turn limit, planet victory, majority vote) happen automatically in [UC-023](use-case-023-system-score-and-end-game.md).

---

**Goal:** As a game master, I want to end a game manually so that a game that cannot continue is closed and no more orders can be submitted.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master of the game

---

## Preconditions

- User is the game master of the game (Game.game_master_user_id).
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
5. System stores the reason with the game. It is shown beside the reports and on the final standings page, not in a report: reports never change after evaluation (UC-012 BR-05).
6. For "End with result", System creates a HallOfFameEntry for each player, as in UC-023 AF-4.
7. System emails every player the reason and, for "End with result", the winner.
8. System shows the game page in its ended state.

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

Test class: `UC003GmEndGame`.

- [x] Main Flow covered (steps 1–8), both choices, and an end before the first evaluation
- [x] AF-1 … AF-5 covered
- [x] BR-01 … BR-05 covered

Decisions where the spec is silent (2026-12-23):

- The open turn gets the new turn status CLOSED (Main Flow step 4). It is never evaluated, and the scheduler skips it. If an evaluation claims the turn at the same moment, ending is refused with AF-4.
- "Locks all of its order sheets": the sheets of the closed turn keep their status (DRAFT or SUBMITTED). They are locked because the turn is closed and the game has ended, so no order can be changed or submitted. They are not marked PROCESSED, because they were never carried out.
- A reason is required, up to 500 characters. It is shown as written, ending with a full stop if it has none.
- (2026-12-24) The reason is stored in `game.end_message`, not as a Galactic Media item: an item added to the last evaluated report would change a finished report (UC-012 BR-05). The closed turn has no report. Games that end on their own (UC-021, UC-023) still announce the end in the Galactic Media of their last turn, because that turn is being evaluated when they end.
- "End with result" ranks the empires as UC-023 AF-4 does, from the GNP table of the last evaluated turn: empires still in the game by GNP, then the eliminated ones. The winner's Hall of Fame entry has the victory type GM_ABORT. Before the first evaluation, turn 0's table decides.
- The admin sees the game page read-only (UC-011 BR-09) and has no "End game" button.
- Every player still in the game or eliminated gets an email once the end is stored (2026-12-23, like the regular end of UC-021): the reason, the winner for "End with result" or "cancelled without a result", and the link to the final standings (for "End with result") or to the report (for "Cancel game"). Disabled accounts get none, and a failing mail does not undo the end.

---

## UI Surface

- **Game administration page:** "End game" button, visible only to the game's GM while the game is ACTIVE.
- **Confirmation dialog:** choice between "End with result" and "Cancel game", plus a reason field.
- **Notice of the end:** on every turn report of the game and on its final standings page: "The game master ended the game on <date>: <reason>".

| Page | Access |
|------|--------|
| Game administration | Game master of the game |
