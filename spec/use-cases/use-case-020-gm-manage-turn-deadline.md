# UC-020: Game Master Manages the Turn Deadline (ZAT)

> The GM sets the deadline for each turn, may postpone it, changes the game's turn rhythm and early evaluation, and sees who has submitted. The evaluation starts by itself at the deadline, or early once all orders are in. Rulebook §1.6, §4.1.

---

**Goal:** As a game master, I want to set and adjust the turn deadline and track submissions so that the game progresses at a pace that suits the players.

**Status:** Implemented
**Date:** 2026-12-22 (additions 2026-12-23: days between turns, early evaluation, automatic start)

---

## Actors

- **Primary actor:** Game Master of the game
- **Secondary actors:** Scheduler (system), which starts the evaluation (UC-021)

---

## Preconditions

- User is the game master of the game (Game.game_master_user_id).
- Game is ACTIVE and the current Turn is OPEN.

---

## Trigger

GM opens the game's turn management page.

---

## Main Flow

1. System shows the current turn number, the deadline, the game settings (days between turns, early evaluation on or off), the eight empires with their order sheet status (none / DRAFT / SUBMITTED), and when the evaluation will start (BR-05).
2. Actor changes the deadline.
3. System validates that the new deadline is in the future.
4. System saves the deadline and shows it in every player's view.
5. When the deadline is reached, System starts the evaluation by itself (UC-021). If it cannot start or fails, the GM can start it with "Evaluate turn".

---

## Alternative Flows

### AF-1: Deadline postponed

**Branches from:** Main Flow step 2
**Condition:** New deadline is later than the current one.

1. System asks for a reason, publishes a Galactic Media item "Deadline postponed to …", and saves. A deadline moved forward needs no reason; it is announced too ("… moved forward to …"), since players may have planned for the old one.
2. Returns to Main Flow step 4.

### AF-2: All orders in early (early evaluation)

**Branches from:** Main Flow step 1
**Condition:** All ACTIVE empires have SUBMITTED before the deadline.

1. If the game has early evaluation on, System sets the early start to one hour after the last submission or change of a submitted sheet (BR-06) and shows every player "All orders are in. The turn is evaluated at … unless orders change." The deadline stays as it is.
2. Every further change to a submitted sheet moves the early start to one hour after that change. If a player withdraws their submission, the early start is dropped until all have submitted again.
3. At the early start, if it is still before the deadline, System starts the evaluation by itself (UC-021) and the order sheets are locked.
4. Whether early evaluation is on or off, the GM sees "Evaluate now" once all orders are in, and can start the evaluation at once (UC-021).

### AF-3: Change the game settings

**Branches from:** Main Flow step 1
**Condition:** The GM changes the days between turns (1–28) or switches early evaluation on or off.

1. System saves the setting. A new number of days applies from the next turn on: the current deadline is not moved (use Main Flow step 2 for that). Switching early evaluation off drops a planned early start; switching it on while all orders are in plans one at once (AF-2 step 1).
2. System publishes a Galactic Media item, e.g. "From the next turn on, turns are evaluated every 10 days." or "Turns are now evaluated early when all orders are in."
3. Returns to Main Flow step 1.

---

## Postconditions

- **On success:** Turn.deadline is updated and visible to all players; changed game settings are stored with the game; the evaluation starts at the deadline or at the early start.
- **On failure:** The deadline is unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Orders can be submitted only until the deadline; after it, the order sheet is read-only. |
| BR-02 | The days between turns are set at the start of the game (UC-011 BR-13), from 1 to 28. Every new deadline is the time the previous evaluation finished plus that many days (UC-021 step 13). A typical rhythm in postal play was 2–4 weeks. |
| BR-03 | Postponement is meant for emergencies; every postponement is announced in the Galactic Media. |
| BR-04 | Only the game's own GM can change its deadline and its settings. |
| BR-05 | The evaluation starts by itself at whichever comes first: the deadline, or, with early evaluation on, the early start. Players and the GM see that time on the order sheet, the dashboard and the turn management page. |
| BR-06 | The early start is one hour after the last submission or change, so players have time for last-minute changes. It is derived from the order sheets (the latest OrderSheet.submitted_at of the ACTIVE empires) rather than stored, so every submission, change and withdrawal moves or drops it by itself. It applies only when every ACTIVE empire has SUBMITTED; empires of disabled players are ACTIVE (data model) and so keep the turn waiting for its deadline. VACANT, RESIGNED and ELIMINATED empires are not counted. |
| BR-07 | The deadline (or early start) is checked at least once a minute; an evaluation starts at most once per turn (the Turn goes from OPEN to EVALUATING exactly once). |

---

## Tests

Test class: `UC020GmManageTurnDeadline`.

- [x] Main Flow steps 1–4 covered
- [x] Main Flow step 5 covered in `UC021SystemEvaluateTurn` (trigger tests, AF-1 retry with "Evaluate turn")
- [x] AF-1 covered (reason dialog, Galactic Media item on the last evaluated turn)
- [x] AF-2 steps 1–2 covered (early start, restart on change, withdrawal drops it, never after the deadline, shown to players and the GM)
- [x] AF-2 steps 3–4 covered in `UC021SystemEvaluateTurn` (start at the early start; "Evaluate now" only once all orders are in). The order sheets lock at the evaluation start, deadline or early start, whichever comes first.
- [x] AF-3 covered
- [x] BR-01 (UC-006/UC-012 locking after the deadline), BR-02 (UC-011), BR-03, BR-04 (admin read-only, others not found), BR-05, BR-06 covered
- [x] BR-07 covered in `UC021SystemEvaluateTurn` (a once-a-minute check; the turn is claimed with one conditional update from OPEN to EVALUATING, so a finished or running evaluation is never started again)

---

## UI Surface

- Turn management page: deadline picker, "Days between turns" and "Evaluate early when all orders are in" with "Save", submission status per empire, "Evaluation starts at …" (deadline or early start), "Evaluate now" once all orders are in, "Evaluate turn" if an automatic start failed.
- Order sheet and dashboard (players): next to the deadline, "All orders are in. The turn is evaluated at … unless orders change." while an early start is planned.

| Page | Route | Access |
|------|-------|--------|
| Turn management | `/games/{gameNumber}/turn`, via "Manage turn" on the game page | Game master of the game; the admin read-only (UC-011 BR-09) |
