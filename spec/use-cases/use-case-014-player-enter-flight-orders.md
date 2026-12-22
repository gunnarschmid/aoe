# UC-014: Player Enters Flight Orders

> The player sends fighters and transporters from an orbit to another planet. Rulebook §0.4, §6.21, §6.36.

---

**Goal:** As a player, I want to send ships from any orbit where I have a fleet to a target planet so that I can attack, defend, scout or reposition.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)

---

## Preconditions

- Game is ACTIVE and the current Turn is OPEN.
- Empire has at least one fleet in orbit (turns_remaining = 0).

---

## Trigger

Player opens the "Flights" section of the order sheet.

---

## Main Flow

1. System lists every orbit where the empire has ships, including orbits of foreign planets (stray units), with the available FI and TR.
2. Actor picks an origin orbit, enters the number of FI and/or TR, and picks the destination planet.
3. System shows the travel time from the distance table (D … D+3) and the expected arrival turn.
4. System reduces the available FI/TR at the origin by the ordered amount.
5. Actor adds more flight orders (several orders from the same origin are allowed).
6. Actor saves the draft.
7. System stores one FlightOrder per row.

---

## Alternative Flows

### AF-1: More ships than available

**Branches from:** Main Flow step 2
**Condition:** The amount ordered is more than the ships in orbit at the origin.

1. System shows an error and caps the input at the available amount.
2. Returns to Main Flow step 2.

### AF-2: Destination equals origin

**Branches from:** Main Flow step 2
**Condition:** Destination is the origin planet.

1. System rejects the row.
2. Returns to Main Flow step 2.

### AF-3: Ally lowers PV on a stray unit's orbit

**Branches from:** evaluation (UC-021)
**Condition:** The owner of the planet where the stray unit is lowers their PV to the player from 2 to 1 in the same turn.

1. Evaluation treats the flight order as a retreat: the ships fly to the player's home planet with +1 turn travel time.

---

## Postconditions

- **On success:** FlightOrders are stored in the draft.
- **On failure:** The draft is unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only ships in orbit (I) can receive orders; ships in transit and ships built this turn cannot. |
| BR-02 | Every ship can fly to any of the 40 planets. |
| BR-03 | Travel time is taken from the distance table: 1 to 4 turns (D to D+3). |
| BR-04 | All players' flight orders are executed at the same time (UC-021). |
| BR-05 | Fleets on the way are shown under their destination and move up one stage per turn: D+3 → D+2 → D+1 → D → I. |
| BR-06 | Each ship may get its own order; one origin may have any number of flight orders. |

---

## Tests

- [ ] Main Flow covered (steps 1–7)
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-06 covered

---

## UI Surface

- Flight order table: origin (with available FI/TR), FI, TR, destination, ETA.
- Optional galaxy map: click origin then destination, distances shown on hover.

| Page | Access |
|------|--------|
| Order sheet – Flights | Authenticated player (own empire, open turn) |
