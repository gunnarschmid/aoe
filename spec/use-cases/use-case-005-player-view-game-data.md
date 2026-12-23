# UC-005: Player Views Their Games (Dashboard)

> A player sees all games they play in and opens one. The content of a single game's turn report is specified in [UC-012](use-case-012-player-view-turn-report.md).

---

**Goal:** As a player, I want an overview of all my games so that I see at a glance where orders are due and can open each game.

**Status:** Implemented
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
2. System shows one card per game: game number and name, the player's ruler name and player number, status (Running, Ended, Resigned, Eliminated), current turn number, and while the player still rules the empire the order sheet status for the current turn (none yet / Draft / Submitted) and the deadline in the browser's time zone; also the player's GNP position in the last turn they took part in. Games still in setup are not shown.
3. System sorts the games the player still rules by deadline (soonest first), followed by ended games and seats the player left, newest first.
4. System also shows the player's waiting-list entries (UC-010) with their position, and a link to the waiting list page. Pending stand-by offers are added with UC-024.
5. Actor clicks a game.
6. System opens the latest turn report of that game (UC-012), with the link "Orders for turn N" to the order sheet (UC-006) while the player can give orders.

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

1. System shows "not found", the same as for an unknown game, so nothing about the game is revealed (UC-012 AF-2).
2. Use case ends.

### AF-3: Game not found

**Branches from:** Main Flow step 5
**Condition:** The game ID is invalid.

1. System shows "not found" (UC-012 AF-2).
2. Use case ends.

---

## Postconditions

- **On success:** Player sees their games and opens the selected game's report.
- **On failure:** Player sees the "not found" page; the dashboard is unchanged. Nothing is changed by this use case.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | A player only sees games in which they hold an Empire, and only their own empire's data. |
| BR-02 | A seat the player left (RESIGNED) or was removed from still appears, read-only, up to the last turn they played. |
| BR-03 | Games whose current turn is open, before its deadline, and has no SUBMITTED order sheet from the player are highlighted ("Orders due"); a DRAFT is still due. After the deadline the card says "Being evaluated". |
| BR-04 | The planned game length is never shown (it is secret, UC-019 BR-01). |

---

## Tests

- [x] Main Flow covered (steps 1–6)
- [x] AF-1, AF-2, AF-3 covered
- [x] BR-01 … BR-04 covered

---

## UI Surface

- **Player dashboard** (start page `/` for every logged-in user but the admin): "Your games" with one card per game in a single column, each card a link to the latest report. The facts of step 2 line up in columns on wide screens and wrap on small ones. Cards with orders due carry an accent edge and an "Orders due" badge (BR-03). Then "Waiting lists" with the own entries ("New game: you are number 1 of 3.") and "Manage waiting lists"; the section is hidden without entries. AF-1 shows the empty text with "Join a waiting list". The buttons "Join a game", "My games as game master" (UC-011, only for game masters) and "Log out" stay below.

| Page | Access |
|------|--------|
| Player dashboard (`/`) | Logged-in user other than the admin |
