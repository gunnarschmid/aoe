# UC-021: System Evaluates a Turn

> The evaluation engine processes all order sheets of a turn in the fixed order of the rulebook and produces the next snapshot. Rulebook §7.1–§7.11, §4.41–§4.46, §6.1, §6.35.

---

**Goal:** As a game master, I want the system to evaluate all orders of a turn by the rules so that every player gets a correct new turn report.

**Status:** Pending (implemented 2026-12-23 for all player orders, combat and the game end; the neutral planets' flight and production plans in steps 4–5 come with UC-027)
**Date:** 2026-12-22 (additions 2026-12-23: automatic start, next deadline from the days between turns)

---

## Actors

- **Primary actor:** Scheduler (system), which starts the evaluation at the deadline or the early start (UC-020 BR-05)
- **Secondary actors:** Evaluation engine (system); Game Master (may start it by hand, UC-020 AF-2 step 4 and Main Flow step 5)

---

## Preconditions

- Game is ACTIVE; the current Turn is OPEN and its deadline has passed, or early evaluation applies (UC-020 AF-2), or the GM starts it by hand with all orders in.

---

## Trigger

The deadline or the early start is reached (checked at least once a minute, UC-020 BR-07), or the GM clicks "Evaluate now" / "Evaluate turn".

---

## Main Flow

1. System sets the Turn to EVALUATING and locks all order sheets. Empires without a SUBMITTED sheet are recorded as NMR (UC-024).
2. **Diplomacy & admin (§7.1):** System applies RelationOrders (effective PV = minimum of both sides), home planet changes and renames.
3. **Cargo loading (§7.2):** System loads cargo ships from orders (whole ships only); it removes the goods and TR from the origin and creates CargoShipments.
4. **Movement (§7.3):** System creates fleets from FlightOrders, moves every fleet and cargo shipment one stage closer, and turns arrivals into orbit fleets. Neutral planets launch fleets according to their strategy (UC-027).
5. **Production orders (§7.4):** For each planet, System builds in the order PDU, FP, OP, RP, FY, TY, FI, TR, cutting what exceeds A, stock or yards, and publishes "… short on (planet)" news. Neutral planets produce according to their strategy (UC-027).
6. **Revolts (§7.5):** For every owned planet with PDU < HD, and for all planets of an empire with PP < 0, System destroys a random 0 … HD PDU (PM% −1 each). If no PDU are left, the planet becomes neutral with PM% 50. Revolts and revolutions are published.
7. **Output & growth (§7.6):** System adds `int(plants × PR)` to FUEL/ORE/RARE, capped at `plants × 10`. It then recalculates PM% (+10, max 250) and GIP, grows A and PR for every multiple of 40 / 200 that GIP passes above the planet's `gip_high_water` (BR-06), raises the high-water mark, and recalculates HD. On neutral planets PDU is set to at least HD.
8. **Political points:** System applies +1 PP per effective PV = 2 and −1 PP per PV = 0, then PP spending (spying, research with 50 % chance each).
9. **Combat (§7.7, §7.8):** System resolves space combat and landing attempts on every planet with a hostile fleet in orbit (UC-022).
10. **Cargo unloading (§7.9):** System unloads arrived cargo where the planet's owner has an own FI in orbit; goods go to the owner, the ships become the owner's TR, and surplus over storage is lost. Other cargo waits in D+0.
11. **Scoring & end (§7.10, §7.11):** System computes the GNP table and checks the victory conditions (UC-023).
12. System writes all snapshots for the new turn, publishes the Galactic Media, delivers secret messages and spy/ally reports, and sets the Turn to EVALUATED.
13. If the game continues, System opens the next Turn with the deadline = the time this evaluation finished + the game's days between turns (UC-011 BR-13, UC-020 BR-02), and emails every player that the new turn report is ready, with the new deadline.

---

## Alternative Flows

### AF-1: Engine error

**Branches from:** any step 2–12
**Condition:** An unexpected error occurs.

1. System rolls back all changes of this evaluation, sets the Turn back to OPEN with the sheets locked, does not start it again by itself, and emails the GM about the error; the GM sees it on the turn management page and can retry with "Evaluate turn".
2. Use case ends.

### AF-2: Game ends

**Branches from:** Main Flow step 11
**Condition:** A victory or end condition is met.

1. System ends the game (UC-023) and does not open a new turn.

---

## Postconditions

- **On success:** Snapshots for turn n exist, the reports are visible, and turn n+1 is OPEN (or the game is ENDED).
- **On failure:** No snapshot of turn n is written; the GM can retry.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | The phase order 7.1 → 7.11 is fixed and is the same for every game. |
| BR-02 | Evaluation is atomic: either every change of a turn is stored or none is. |
| BR-03 | A finished evaluation cannot be repeated or changed (§1.7). |
| BR-04 | Random decisions (revolts, research, neutral moves, ties) come from a seeded random source stored with the Turn, so an evaluation can be reproduced for auditing. |
| BR-05 | HD is checked for revolts before growth: if A grows and pushes HD above PDU during growth, there is no revolt this turn. |
| BR-06 | GIP = FP + OP + RP + int(A × PR / 20) + int(SP / 10). A rises by 1 for every multiple of 40, and PR by 0.016 for every multiple of 200, that GIP rises above the planet's highest GIP so far (`gip_high_water`). GIP falling and climbing back to a level already reached gives no growth. See data model "GIP High-Water Mark". |
| BR-09 | PR never decreases. A decreases only by C0 cargo loading. `gip_high_water` never decreases and is kept on change of owner. |
| BR-07 | HD = int((A − 1) / 40) + 1. |
| BR-08 | Orders for planets or ships the empire no longer controls at that phase are skipped silently. |

---

## Tests

Test class: `UC021SystemEvaluateTurn`; combat in `UC022SystemResolveCombat`.

- [x] Main Flow step 1 covered (sheets PROCESSED, NMR counted and published; VACANT empires count as NMR without news)
- [x] Main Flow step 2 covered: relation orders in `UC016PlayerChangePoliticalRelation`, home planet changes and renames in `UC017PlayerSpecialOrders`
- [x] Main Flow steps 3 and 10 covered in `UC015PlayerEnterCargoOrders`
- [x] Main Flow step 4 covered for player flights; neutral flight plans come with UC-027
- [x] Main Flow step 5 covered for player production (cut as in UC-013, "… runs short on …" news); neutral production plans come with UC-027
- [x] Main Flow steps 6, 7 covered (revolts, revolutions, output, PM%, growth, HD, neutral PDU up to HD)
- [x] Main Flow step 8 covered: PP from PV here, PP spending in `UC017PlayerSpecialOrders`
- [x] Main Flow step 9 covered (UC-022)
- [x] Main Flow step 11 covered (UC-023: GNP, elimination, planet victory, turn limit, last empire standing); also UC-019 steps 5–6 for GAME_LENGTH and RULE_QUESTION here, EXTENSION, ABORT and tied rule questions in `UC019PlayerVote`
- [x] Main Flow steps 12–13 covered for snapshots, Galactic Media, the next turn and the emails; spy reports in `UC017PlayerSpecialOrders`, player press and secret messages in `UC018PlayerSendPressAndMessages`
- [x] AF-1 covered (rollback, turn OPEN with sheets locked, error on the page and by email to the GM, no automatic restart, retry with "Evaluate turn")
- [x] AF-2 covered
- [x] BR-02, BR-03, BR-04, BR-05, BR-06, BR-07, BR-08, BR-09 covered; BR-01 by the fixed order in `TurnEngine`
- [x] GIP high-water example covered
- [x] Rulebook worked examples covered

Decisions where the rules are silent (2026-12-23):

- The engine reads the snapshot of the previous turn and writes a complete snapshot (planets, empires, relations, fleets, cargo) for the evaluated turn.
- The new deadline is the end of the evaluation, to the minute, plus the days between turns.
- Ships that flee go to their home planet; if the fight was at their home planet, to their nearest other planet; neutral ships go to the nearest other neutral planet. Without such a planet they are lost.
- Transporters that conquered a planet stay in orbit there.
- An eliminated empire's remaining FI are disbanded, and it gets no snapshot in later turns.
- Without any GAME_LENGTH ballot the game gets the middle of the range, 20 turns. A RULE_QUESTION without votes or with a tie keeps the official rule (the GM's tie-break, UC-019 BR-05, is still open).
- Mails go to players of ACTIVE and ELIMINATED empires with an enabled account; deadlines in mails are in UTC.

---

## UI Surface

- "Evaluate now" / "Evaluate turn" confirmation dialog listing the NMR empires (only for a start by hand).
- Progress and result page for the GM, with a summary: combats, ownership changes, revolts, shortages. Built as the "Last evaluation" section of the turn management page (counts and the system's Galactic Media items); an evaluation runs while the GM waits. A failed evaluation shows its error with "Evaluate turn".

| Page | Access |
|------|--------|
| Turn management – Evaluate (`/games/{gameNumber}/turn`) | Game master of the game |
