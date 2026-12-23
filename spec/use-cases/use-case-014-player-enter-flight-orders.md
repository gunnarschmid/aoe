# UC-014: Player Enters Flight Orders

> The player sends fighters and transporters from an orbit to another planet. Rulebook §0.4, §6.21, §6.36.

---

**Goal:** As a player, I want to send ships from any orbit where I have a fleet to a target planet so that I can attack, defend, scout or reposition.

**Status:** Implemented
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

1. System lists every orbit where the empire has ships, including orbits of foreign planets (stray units), with the FI and TR in orbit and what is left of them. The ships are those in orbit in the snapshot of the last evaluated turn.
2. Actor picks an origin orbit, enters the number of FI and/or TR, and picks the destination planet.
3. System shows the travel time from the distance table (D … D+3) and the expected arrival turn: the turn whose evaluation brings the ships into orbit, i.e. the current turn plus the distance (D arrives with this turn's evaluation, D+3 three turns later).
4. System reduces the available FI/TR at the origin by the ordered amount.
5. Actor adds more flight orders (several orders from the same origin are allowed).
6. System saves every flight at once when the actor adds it (UC-006: drafts autosave; a submitted sheet stays SUBMITTED). The actor can remove a flight order again; its ships are available again.
7. System stores one FlightOrder per row. The summary lists each flight with its ships and arrival turn.

---

## Alternative Flows

### AF-1: More ships than available

**Branches from:** Main Flow step 2
**Condition:** The amount ordered is more than the ships in orbit at the origin.

1. System caps the input at the amount left and shows "Only n left" at the field. The service rejects a flight with more ships than are left ("Only n FI and m TR are left in orbit at …").
2. Returns to Main Flow step 2.

### AF-2: Destination equals origin

**Branches from:** Main Flow step 2
**Condition:** Destination is the origin planet.

1. The origin is not offered as a destination; the service rejects such a row ("Pick a destination other than the origin.").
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

Test class: `UC014PlayerEnterFlightOrders`.

- [x] Main Flow covered (steps 1–7)
- [x] AF-1, AF-2 covered
- [ ] AF-3 open until UC-021 (evaluation)
- [x] BR-01, BR-02, BR-03, BR-06 covered
- [ ] BR-04 open until UC-021 (evaluation)
- [x] BR-05 covered by UC-012 (the turn report shows fleets under their destination by stage)

---

## UI Surface

- Flights tab of the order sheet (`/games/N/orders`): a hint on autosave and arrival; "Ships in orbit" with one row per orbit (planet, FI and TR in orbit, what is left); a form with From (orbit), FI and TR (with "n left"), To (all other planets, each with its stage D … D+3), "Add flight" and the travel line "Travel D+1, 2 turns. Arrives with turn N."; "Flight orders" with one row per order (route, ships, stage and arrival turn, "Remove"). Without ships in orbit: "You have no ships in orbit." and no form. After the deadline: no form and no Remove buttons.
- A galaxy map to pick origin and destination is not built yet.

| Page | Access |
|------|--------|
| Order sheet – Flights | Authenticated player (own empire, open turn) |
