# UC-005: Player Views Their Games (Dashboard)

> A player sees all games they play in and opens one. The content of a single game's turn report is specified in [UC-012](use-case-012-player-view-turn-report.md).

---

**Goal:** As a player, I want an overview of all my games so that I see at a glance where orders are due and can open each game.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (a user who holds an Empire in at least one game)

---

## Preconditions

- User is authenticated and is not the admin.

---

## Trigger

Player opens their dashboard (the start page after login).

---

## Main Flow

1. System loads all Empires linked to the player, in ACTIVE and ENDED games.
2. System shows one row per game: game number and name, the player's ruler name and player number, game status, current turn number, deadline, order sheet status for the current turn (none / DRAFT / SUBMITTED), and the player's current GNP position.
3. System sorts active games by deadline (soonest first), followed by ended games.
4. System also shows the player's waiting-list entries (UC-010) and any pending stand-by offer (UC-024).
5. Actor clicks a game.
6. System opens the latest turn report of that game (UC-012), with a link to the order sheet if the turn is OPEN.

---

## Alternative Flows

### AF-1: No games yet

**Branches from:** Main Flow step 1
**Condition:** The player has no Empire in any game.

1. System shows an empty state: "You are not playing in any game yet." with a link to the waiting list (UC-010).
2. Use case ends.

### AF-2: Foreign game requested

**Branches from:** Main Flow step 5
**Condition:** The player opens a game (e.g. by URL) in which they have no Empire.

1. System shows "You are not a ruler in this game."
2. Use case ends.

### AF-3: Game not found

**Branches from:** Main Flow step 5
**Condition:** The game ID is invalid.

1. System shows "Game not found."
2. Use case ends.

---

## Postconditions

- **On success:** Player sees their games and opens the selected game's report.
- **On failure:** Player stays on the dashboard with an error message.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | A player only sees games in which they hold an Empire, and only their own empire's data. |
| BR-02 | A seat the player left (RESIGNED) or was removed from still appears, read-only, up to the last turn they played. |
| BR-03 | Games whose current turn has no SUBMITTED order sheet from the player are highlighted. |
| BR-04 | The planned game length is never shown (it is secret, UC-019 BR-01). |

---

## Tests

- [ ] Main Flow covered (steps 1–6)
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-04 covered

---

## UI Surface

- **Player dashboard:** table or cards of the player's games with the columns of step 2; a highlight for orders due; a section for waiting-list entries and stand-by offers.

| Page | Access |
|------|--------|
| Player dashboard | Authenticated player |
