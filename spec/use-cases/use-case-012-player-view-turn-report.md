# UC-012: Player Views the Turn Report (Auswertung)

> The player reads their individual evaluation for a turn. Rulebook §4.2–§4.9, §5.1. Refines UC-005.

---

**Goal:** As a player, I want to see my turn report so that I can assess my empire and plan my next orders.

**Status:** Pending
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

Player opens a game from their dashboard, or selects an earlier turn in the turn selector.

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
**Condition:** Player tries to open another empire's report.

1. System denies access ("Not your empire").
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
| BR-03 | The ally report threshold is `2 × turn number + 10` fighters, summed per planet; it lists FI and TR in orbit and all ships in transit. |
| BR-04 | Ally reports are sent automatically for every effective PV = 2, without any order. |
| BR-05 | The reports of a turn never change after evaluation. |
| BR-06 | The author of player press in the Galactic Media is never revealed; only the chosen signature is shown. |
| BR-07 | Planet and ruler names are shown as they are in the selected turn. |

---

## Tests

- [ ] Main Flow covered (steps 1–11)
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-07 covered

---

## UI Surface

- Turn report page with tabs or sections: Overview (PV and status), Planets, Fleets, GNP, Combat, Intelligence (ally and spy reports, messages), Galactic Media.
- Turn selector to browse earlier turns.
- Glossary tooltips for all abbreviations (A, PR, HD, PM%, …).

| Page | Access |
|------|--------|
| Turn report | Authenticated player (own empire) |
