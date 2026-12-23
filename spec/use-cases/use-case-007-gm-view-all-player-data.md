# UC-007: Game Master Views All Empires of a Game

> The GM sees every empire of a game, including the identities hidden from players, and can open any empire's reports and orders.

---

**Goal:** As a game master, I want to see all empires, their players and their orders in my game so that I can monitor progress, answer rule questions and prepare the evaluation.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master of the game

---

## Preconditions

- User is the game master of the game (Game.game_master_user_id).

---

## Trigger

GM opens "Empires" on the game administration page.

---

## Main Flow

1. System loads the eight Empires of the game.
2. System shows one row per empire: player number, ruler and empire name, the player's username and email, status (ACTIVE / ELIMINATED / RESIGNED / VACANT), consecutive NMR count, order sheet status for the current turn with submitted_at, number of planets, and GNP position.
3. Actor clicks an empire.
4. System shows that empire's turn report for the latest evaluated turn (as in UC-012), with a turn selector for earlier turns.
5. System also shows the empire's order sheet for the current turn, read-only, and its order sheets of earlier turns.

---

## Alternative Flows

### AF-1: Permission denied

**Branches from:** Main Flow step 1
**Condition:** User is not the GM of this game.

1. System shows "You do not have permission to view this game's empires."
2. Use case ends.

### AF-2: Game not found

**Branches from:** Main Flow step 1
**Condition:** The game ID is invalid.

1. System shows "Game not found."
2. Use case ends.

### AF-3: Vacant seat

**Branches from:** Main Flow step 2
**Condition:** An empire is VACANT.

1. System shows the seat without a player and offers "Offer to stand-by" (UC-024).
2. Continues with Main Flow step 3.

---

## Postconditions

- **On success:** GM sees the full state of every empire; nothing is changed.
- **On failure:** No data is shown.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only the game's own GM sees all empires, player identities and contact details. |
| BR-02 | The GM sees orders of the current turn, including drafts, but cannot edit them. |
| BR-03 | The GM can view ACTIVE and ENDED games. |
| BR-04 | The GM also sees the hidden authors of player press and the senders of secret messages. |

---

## Tests

Test class: `UC007GmViewAllEmpires`.

- [x] Main Flow covered (steps 1–5)
- [x] AF-1, AF-2, AF-3 covered
- [x] BR-01 … BR-04 covered

Decisions where the spec is silent (2026-12-23):

- The overview is the Empires table on the game administration page. For the game's own GM it gains the columns Empire, Email, Orders (Draft, or Submitted with the time; only while the game is running), Planets and GNP, and the ruler's name links to the empire. The admin keeps the read-only table of UC-011 BR-09, without contact details or links (BR-01).
- The empire detail is its own page, `games/{n}/admin/empires/{player}/{turn}`. It shows the empire's report in the UC-012 layout with a report turn selector, an empire selector to switch empires, and an "Orders" tab. That tab has its own turn selector, from the current turn back to turn 1, and shows the sheet like the order summary of UC-006, without buttons. It adds the full press text and the text of every message.
- Without a turn number the detail page shows the latest turn the empire took part in.
- BR-04: in the GM's view, player press shows "Written by Ruler N (username)", and every message shows "Sent by Ruler N (username)", marked "only you see this". The players' own reports are unchanged.
- Order issues (warnings and errors) are shown for the current turn only; earlier sheets show their orders as entered.
- AF-1 and AF-2 apply to the detail page. The administration page keeps UC-011 BR-09: anyone else gets "not found".
- A game in set-up has no empires to view yet (BR-03).

---

## UI Surface

- **Empires overview:** table of the eight empires with the columns of step 2.
- **Empire detail:** turn report (UC-012 layout) plus read-only order sheet, with a turn selector.

| Page | Access |
|------|--------|
| Empires overview | Game master of the game |
| Empire detail | Game master of the game |
