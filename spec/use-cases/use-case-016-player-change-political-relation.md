# UC-016: Player Changes a Political Relation (PV)

> The player declares war, neutrality or alliance towards another empire. Rulebook §0.2, §4.3, §6.31.

---

**Goal:** As a player, I want to change my declared relation to another empire so that I can attack it, ally with it, or stop fighting it.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)

---

## Preconditions

- Game is ACTIVE and the current Turn is OPEN.

---

## Trigger

Player opens the "Diplomacy" section of the order sheet.

---

## Main Flow

1. System shows players 1–8 with ruler name, my declared PV, and the current effective PV.
2. Actor sets a new declared PV for one empire.
3. System shows the effect: lowering takes effect immediately at evaluation; raising takes effect only if the other side also declares at least that value.
4. Actor saves the draft.
5. System stores a RelationOrder.

---

## Alternative Flows

### AF-1: Step larger than 1

**Branches from:** Main Flow step 2
**Condition:** New value differs from the current declared value by more than 1 (e.g. 0 → 2).

1. System rejects the value: "PV can only change by 1 per turn."
2. Returns to Main Flow step 2.

### AF-2: Self or neutral

**Branches from:** Main Flow step 2
**Condition:** Target is the player's own empire or Neutral.

1. System does not offer these targets (PV to self is always 1, PV to neutral is always 0).

---

## Postconditions

- **On success:** RelationOrder stored in the draft.
- **On failure:** The draft is unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | PV values: 0 = war, 1 = neutral, 2 = alliance. All start at 1. |
| BR-02 | Effective PV = the lower of both sides' declared values. |
| BR-03 | Declared values change by at most 1 per turn. |
| BR-04 | Without a RelationOrder the declared value stays the same. |
| BR-05 | PV changes are applied first in evaluation, before any flight (UC-021), so a player can drop to 0 and attack in the same turn. |
| BR-06 | Each effective PV = 2 gives +1 PP per turn and each PV = 0 gives −1 PP per turn. |
| BR-07 | Effective PV = 2 sends an ally report to the partner every turn (UC-012 BR-03). |

---

## Tests

Test class: `UC016PlayerChangePoliticalRelation` (the order sheet, and the relation orders in the evaluation, UC-021 step 2).

- [x] Main Flow covered (steps 1–5)
- [x] AF-1, AF-2 covered
- [x] BR-01 … BR-07 covered

Decisions where the rules are silent (2026-12-23):

- The section lists every other empire still in the game; eliminated empires have no relations any more.
- The other side's declared value is never shown, only the effective PV, so raising says "takes effect only if … also declares at least …" without revealing what they declare.
- Picking the value already declared removes the order (BR-04); one order per empire, changed in place.
- The evaluation applies at most one step even for an order that got past the sheet (BR-03).

---

## UI Surface

- Diplomacy row per empire: ruler name, effective PV (badge), my declared PV (0/1/2 toggle, only ±1 enabled).

| Page | Access |
|------|--------|
| Order sheet – Diplomacy (`/games/{gameNumber}/orders`, tab "Diplomacy") | Authenticated player (own empire, open turn) |
