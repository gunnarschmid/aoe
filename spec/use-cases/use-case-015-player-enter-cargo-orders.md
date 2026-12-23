# UC-015: Player Enters Cargo Flights

> The player converts transporters into cargo ships (C0–C9) to move workforce, goods or facilities between planets. Rulebook §6.35, §7.2, §7.9.

---

**Goal:** As a player, I want to ship workforce, goods or facilities from one of my planets to another planet so that I can develop or supply it.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)

---

## Preconditions

- Game is ACTIVE and the current Turn is OPEN.
- Empire owns the origin planet and has TR and at least one own FI in its orbit.

---

## Trigger

Player opens the "Cargo" section of the order sheet.

---

## Main Flow

1. System lists the owned planets that have own TR and own FI in orbit.
2. Actor picks the origin, the cargo type (C0–C9), the number of ships and the destination.
3. System shows the load (e.g. 3 × C2 = 12 FP), the travel time, and the stock left at the origin after loading.
4. System warns if loading PDU would drop PDU below HD, or if the destination may not have enough storage for FUEL/ORE/RARE.
5. Actor saves the draft.
6. System stores the CargoOrder (notation `origin/Ctype/count/destination`).

---

## Alternative Flows

### AF-1: Not enough goods or TR

**Branches from:** Main Flow step 3
**Condition:** Goods or TR in orbit cover fewer ships than ordered.

1. System shows how many ships would actually be loaded (ships are never partly loaded); if none can be loaded, the order would fail.
2. Actor adjusts or keeps the order.
3. Returns to Main Flow step 5.

### AF-2: No air superiority

**Branches from:** Main Flow step 1
**Condition:** No own FI in orbit of the origin.

1. System does not offer the planet as an origin.

---

## Postconditions

- **On success:** CargoOrder stored in the draft.
- **On failure:** The draft is unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Loads per ship: C0 8 A, C1 1 PDU, C2 4 FP, C3 5 OP, C4 2 RP, C5 40 FUEL, C6 50 ORE, C7 20 RARE, C8 1 FY, C9 1 TY. |
| BR-02 | Each cargo ship uses one TR from the orbit; ships are never partly loaded. |
| BR-03 | Loading needs air superiority: at least one own (not allied) FI in orbit. Unloading needs the same at the destination; otherwise the cargo waits in "D+0". |
| BR-04 | Cargo is loaded before production; the loaded goods are not available for production this turn. |
| BR-05 | Cargo ships are neutral: they cannot be attacked and do not count for anyone's GNP while in flight. |
| BR-06 | Cargo is unloaded after combat and landing; the goods are available from the next turn on. |
| BR-07 | Goods and the ships (turned back into TR) belong to whoever owns the destination planet at unloading, regardless of the sender. |
| BR-08 | FUEL/ORE/RARE over the destination's storage capacity is lost on unloading. |
| BR-09 | Cargo in transit for more than one turn appears in every empire's fleet overview. |

---

## Tests

Test class: `UC015PlayerEnterCargoOrders` (the order sheet, and loading and unloading in the evaluation, UC-021 steps 3 and 10).

- [x] Main Flow covered (steps 1–6)
- [x] AF-1, AF-2 covered
- [x] BR-01 … BR-09 covered

Decisions where the rules are silent (2026-12-23):

- Orders load in the order they were entered, each from what the earlier ones left. The sheet shows for every order what it would load ("2 of 3 × C7 = 40 RARE") and keeps orders that cannot be loaded in full, with a warning (AF-1).
- Every other planet is a destination, as for flights. Cargo travels like a fleet (distance table, D … D+3) and arrives with the evaluation of turn + distance.
- Cargo is loaded first, so its TR are no longer free for flight orders; if flights were entered first and cargo takes their TR, the sheet warns that the flights will be cut.
- Warnings, never errors: PDU below HD at the origin, too little room for FUEL/ORE/RARE at an own destination (as of the last report), no own FI at an own destination, and a destination that is not the empire's (BR-07).
- Cargo that arrives where the owner has no FI waits in D+0 and is unloaded in a later evaluation once the owner has FI there. A neutral planet's cargo is unloaded if neutral FI are in orbit.
- In the report, cargo one evaluation away shows "D" like a fleet; waiting cargo shows "D+0".

---

## UI Surface

- Cargo order table: origin, cargo type (select with load description), number of ships, destination, computed load, ETA, warnings.

| Page | Access |
|------|--------|
| Order sheet – Cargo (`/games/{gameNumber}/orders`, tab "Cargo") | Authenticated player (own empire, open turn) |
