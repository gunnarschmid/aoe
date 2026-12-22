# UC-020: Game Master Manages the Turn Deadline (ZAT)

> The GM sets the deadline for each turn, may postpone it, and sees who has submitted. Rulebook §1.6, §4.1.

---

**Goal:** As a game master, I want to set and adjust the turn deadline and track submissions so that the game progresses at a pace that suits the players.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master of the game

---

## Preconditions

- User is the game master of the game (Game.game_master_user_id).
- Game is ACTIVE and the current Turn is OPEN.

---

## Trigger

GM opens the game's turn management page.

---

## Main Flow

1. System shows the current turn number, the deadline, and the eight empires with their order sheet status (none / DRAFT / SUBMITTED).
2. Actor changes the deadline.
3. System validates that the new deadline is in the future.
4. System saves the deadline and shows it in every player's view.
5. When the deadline has passed, System offers "Evaluate turn" (UC-021).

---

## Alternative Flows

### AF-1: Deadline postponed

**Branches from:** Main Flow step 2
**Condition:** New deadline is later than the current one.

1. System asks for a reason, publishes a Galactic Media item "Deadline postponed to …", and saves.
2. Returns to Main Flow step 4.

### AF-2: All orders in early

**Branches from:** Main Flow step 1
**Condition:** All active empires have SUBMITTED.

1. System offers "Evaluate now" before the deadline.
2. Continues with UC-021.

---

## Postconditions

- **On success:** Turn.deadline is updated and visible to all players.
- **On failure:** The deadline is unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Orders can be submitted only until the deadline; after it, the order sheet is read-only. |
| BR-02 | A typical rhythm is 2–4 weeks between evaluations (default suggestion for the next deadline). |
| BR-03 | Postponement is meant for emergencies; every postponement is announced in the Galactic Media. |
| BR-04 | Only the game's own GM can change its deadline. |

---

## Tests

- [ ] Main Flow covered (steps 1–5)
- [ ] AF-1, AF-2 covered
- [ ] BR-01 … BR-04 covered

---

## UI Surface

- Turn management page: deadline picker, submission status per empire, "Evaluate turn" button.

| Page | Access |
|------|--------|
| Turn management | Game master of the game |
