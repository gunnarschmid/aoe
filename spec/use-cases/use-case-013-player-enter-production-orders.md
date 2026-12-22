# UC-013: Player Enters Production Orders

> The player orders what each owned planet builds this turn. Rulebook §6.1–§6.18, §7.4.

---

**Goal:** As a player, I want to enter production orders per planet so that my planets build defenses, factories, yards and ships.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)

---

## Preconditions

- Game is ACTIVE and the current Turn is OPEN.
- Player's OrderSheet for this turn is in DRAFT (it is created on first edit).

---

## Trigger

Player opens the "Production" section of the order sheet.

---

## Main Flow

1. System lists every planet the empire owns, with its current A, FUEL, ORE, RARE, FY, TY, HD and PDU.
2. Actor enters quantities for PDU, FP, OP, RP, FY, TY, FI and TR on a planet.
3. System recalculates the A used, the FUEL/ORE/RARE used and the yard capacity used, and shows what is left.
4. System warns if PDU after production would still be below HD.
5. Actor repeats steps 2–4 for other planets.
6. Actor saves the draft.
7. System stores one ProductionOrder per planet with non-zero values.

---

## Alternative Flows

### AF-1: Over budget

**Branches from:** Main Flow step 3
**Condition:** Orders exceed A, the stock, or the number of FY/TY.

1. System highlights the over-budget values and shows how the order would be cut during evaluation (in the order PDU, FP, OP, RP, FY, TY, FI, TR).
2. Actor may adjust or save anyway.
3. Returns to Main Flow step 5.

### AF-2: Planet lost meanwhile

**Branches from:** Main Flow step 7
**Condition:** This cannot happen during an OPEN turn, because ownership changes only during evaluation. If it happens at evaluation time, the orders are ignored.

1. Evaluation ignores production orders for planets the empire no longer owns.

---

## Postconditions

- **On success:** ProductionOrders are stored in the draft order sheet.
- **On failure:** The draft is unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Workforce cost: PDU 15, FP 5, OP 4, RP 10, FY 15, TY 20, FI 10, TR 20 A. |
| BR-02 | FI also need 1 FUEL, 1 ORE and 3 RARE; TR need 2 FUEL, 3 ORE and 1 RARE. |
| BR-03 | Each FY builds at most 1 FI per turn; each TY builds at most 1 TR per turn. Yards built this turn are counted. |
| BR-04 | Unused A is lost; it cannot be saved for later turns. |
| BR-05 | Orders that do not fit are cut in the order PDU → FP → OP → RP → FY → TY → FI → TR, and a "… short on (planet)" news item is published. |
| BR-06 | Goods loaded onto cargo ships this turn (UC-015) are not available for production. |
| BR-07 | Ships built this turn stay in the yard; they defend in combat but can only receive flight orders next turn. |
| BR-08 | Quantities are non-negative integers. |

---

## Tests

- [ ] Main Flow covered (steps 1–7)
- [ ] AF-1, AF-2 covered
- [ ] BR-01 … BR-08 covered

---

## UI Surface

- Production grid: one row per planet, columns PDU … TR, live "A left / FUEL / ORE / RARE / yards" counters, a warning badge when PDU < HD.

| Page | Access |
|------|--------|
| Order sheet – Production | Authenticated player (own empire, open turn) |
