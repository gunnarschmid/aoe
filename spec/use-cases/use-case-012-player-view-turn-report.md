# UC-012: Player Views the Turn Report (Auswertung)

> The player reads their individual evaluation for a turn. Rulebook §4.2–§4.9, §5.1. Refines UC-005.

---

**Goal:** As a player, I want to see my turn report so that I can assess my empire and plan my next orders.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an Empire in the game)

---

## Preconditions

- Player has an Empire in the game.
- At least Turn 0 has been evaluated.

---

## Trigger

Player opens a game from their dashboard (UC-005), or selects an earlier turn in the turn selector.

---

## Main Flow

1. System loads the latest EVALUATED turn (or the selected one) for the player's empire.
2. System shows the **header**: ruler name, game number, turn number, next deadline.
3. System shows the **PV overview**: the effective PV to players 1–8.
4. System shows a **planet report** for every owned planet: number, name, owner, GIP, PM%, A, PR, HD, FUEL, ORE, RARE, PDU, FP, OP, RP, FY, TY, FI and TR in orbit.
5. System shows the **GNP table**: rank in each of the 12 categories and the GNP for all eight empires.
6. System shows the **fleet overview**, grouped by destination planet: own ships in orbit (I) and in transit (D … D+3), plus all cargo shipments still in transit.
7. System shows the **status report**: empire totals (A, SP, GIP, …), FM%, TM% and PP.
8. System shows **combat reports** for every planet where the empire was involved (UC-022).
9. System shows **ally reports**: for every empire with effective PV = 2, its PV table and its fleets above the reporting threshold.
10. System shows **spy reports** and **secret messages** received this turn.
11. System shows the **Galactic Media** of this turn.

---

## Alternative Flows

### AF-1: Empire eliminated or resigned

**Branches from:** Main Flow step 1
**Condition:** Empire status is ELIMINATED or RESIGNED.

1. System shows the reports up to the last turn the empire was active, read-only, and the Galactic Media of all later turns.
2. Use case ends.

### AF-2: Foreign empire requested

**Branches from:** Main Flow step 1
**Condition:** Player tries to open the report of a game they have no empire in, or of a turn that is not evaluated yet. The URL names only the game and the turn, never an empire, so a player can only ever get their own report.

1. System shows "not found", the same as for a game number that does not exist, so nothing about the game is revealed (as UC-011 BR-09). The game master has no empire either; they see the empires through UC-007.
2. Use case ends.

### AF-3: No combat, no allies, no messages

**Branches from:** Main Flow steps 8–10
**Condition:** The section has no data.

1. System hides the section.
2. Continues with the next step.

---

## Postconditions

- **On success:** Player has seen the report; nothing is changed.
- **On failure:** No data of other empires is revealed.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | A player sees planet details only for own planets, spied planets (snapshot of the previous turn) and planets in combat reports they are part of. |
| BR-02 | PP appear only in the player's own status report, but are part of the public GNP table ranks. |
| BR-03 | The ally report threshold is `2 × turn number + 10` fighters, summed per destination planet over orbit and transit; a planet is reported when the sum reaches the threshold. It lists FI and TR in orbit and all ships in transit to that planet. |
| BR-04 | Ally reports are sent automatically for every effective PV = 2, without any order. |
| BR-05 | The reports of a turn never change after evaluation. |
| BR-06 | The author of player press in the Galactic Media is never revealed; only the chosen signature is shown. |
| BR-07 | Planet and ruler names are shown as they are in the selected turn. |

---

## Tests

- [x] Main Flow covered (steps 1–11)
- [x] AF-1, AF-2, AF-3 covered
- [x] BR-01 … BR-07 covered

---

## UI Surface

- Turn report page (`/games/N/report` for the latest turn, `/games/N/report/T` for turn T): heading "<ruler>, turn T", subtitle with game, empire name and player number, the turn selector and the next deadline in the browser's time zone.
- Tabs: Overview (status as tiles, political relations with PV badges 0 hostile / 1 neutral / 2 allied), Planets, Fleets (own ships by planet and stage I, D … D+3; cargo in transit), GNP (12 ranks and GNP, own row highlighted), Combat, Intelligence (ally reports, spy reports, secret messages; "Unknown sender" when the sender is hidden), Galactic Media (source or press signature, then the text). Combat and Intelligence appear only when they have content (AF-3). For a turn after the empire left only Galactic Media is shown, with a note (AF-1).
- Wide tables scroll sideways on small screens, with number and name kept in view.
- For an ended game: "The game has ended." in place of the next deadline, a "Final standings" link (UC-023), and, when the game master ended it, a notice with the date and their reason above the tabs (UC-003). The notice is not part of the report, which stays as it was evaluated (BR-05).
- Glossary tooltips for all abbreviations (A, PR, HD, PM%, Stage, …).

| Page | Access |
|------|--------|
| Turn report | Logged-in user with an empire in the game; everyone else "not found" (AF-2) |
