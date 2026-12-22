# UC-027: System Plays the Neutral Planets

> During each evaluation, the system decides production and fleet movements for every neutral planet according to its assigned strategy. Rulebook §0.1, §7.3, §7.4, §7.6. Called from [UC-021](use-case-021-system-evaluate-turn.md) steps 4 and 5.

---

**Goal:** As a player, I want neutral planets to act by a known, consistent behaviour so that they are a predictable part of the game's challenge.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Evaluation engine (system)

---

## Preconditions

- An evaluation is running (UC-021).
- Every neutral planet has an assigned strategy (UC-026).

---

## Trigger

UC-021 reaches the movement phase (step 4) or the production phase (step 5).

---

## Main Flow

1. In the movement phase, for each neutral planet with ships in orbit, System asks the planet's strategy for its **flight plan**: which FI and TR fly to which target.
2. System turns the flight plan into fleets owned by Neutral, exactly like player flight orders (UC-014).
3. In the production phase, for each neutral planet, System asks the planet's strategy for its **production plan**: quantities of PDU, FP, OP, RP, FY, TY, FI and TR.
4. System executes the production plan with the same costs, limits and cutting order as player orders (UC-013 BR-01 … BR-05).
5. In the growth phase (UC-021 step 7), System sets PDU to at least HD on every neutral planet, free of charge.

---

## Alternative Flows

### AF-1: Strategy returns an invalid plan

**Branches from:** Main Flow step 2 or 4
**Condition:** The plan exceeds what is in orbit, or uses a negative or unknown value.

1. System cuts the plan to what is possible, as for player orders, and records a warning for the GM in the evaluation summary.
2. Continues with the next planet.

---

## Postconditions

- **On success:** Neutral fleets have moved and neutral planets have produced according to their strategies.

---

## Business Rules

### Common rules for all strategies

| ID | Rule |
|----|------|
| BR-01 | All neutral planets form one side, "Neutral" (player 0). Every empire has PV 0 to Neutral. Neutral fleets attack any empire's planet they arrive at, and reinforce any neutral planet they arrive at. |
| BR-02 | A planet conquered by neutral TR becomes neutral (PM% 50) and gets a strategy as in UC-026 BR-04. |
| BR-03 | Neutral fleets have a fixed FM% and TM% of 100. Neutral planets have no PP, send no cargo, and have no diplomacy. |
| BR-04 | Production costs are the same as for players. PDU up to HD are free (§7.6); PDU beyond HD cost 15 A each. |
| BR-05 | Each planet decides on its own; planets do not coordinate. |
| BR-06 | Strategies may read the whole current game state. Every random choice uses the evaluation's seeded random source (UC-021 BR-04). |
| BR-07 | A strategy is a pluggable component with a unique key, a name, a description, a production plan and a flight plan. New strategies are added by registering a new component; the data model does not change. |

### CLASSIC (rulebook behaviour, default)

| ID | Rule |
|----|------|
| BR-10 | Production: as many FI as yards and stock allow, then as many TR as possible, and the remaining A on FY and factories (FP, OP, RP in turn) (§7.4). |
| BR-11 | Flights: each turn a random share (0–100 %) of the FI and TR in orbit flies to one randomly chosen other planet (§7.3). |

### DEFENSIVE

| ID | Rule |
|----|------|
| BR-20 | Production: PDU first, until PDU reaches 3 × HD; then FI up to yard and stock limits; then factories in the ratio FP : OP : RP = 1 : 1 : 3 (the FI cost ratio); then FY. No TR. |
| BR-21 | Flights: none. All ships stay in orbit to defend. |
| BR-22 | This is a deviation from the official rules: under the rulebook, neutral planets never build PDU beyond HD (§7.6). |

### AGGRESSIVE

| ID | Rule |
|----|------|
| BR-30 | Production: FI and TR in the ratio 3 : 1 up to yard and stock limits; then TY until there is at least 1 TY per 3 FY; then factories in the ratio of the ship costs; then FY. No PDU beyond HD. |
| BR-31 | Target choice: among empire-owned planets at distance D or D+1, the one where the planet's fleet has the best chance of winning. Attack strength is FI × 100; defence strength is the target's FI × FM% (× PM% if PM% > 100) plus allied FI. |
| BR-32 | Launch: the planet sends its fleet only if its estimated attack strength is at least 1.5 × the target's defence strength, and its TR can beat the PDU (TR × 100 × 1.5 > PDU × PM%). A garrison of 25 % of its FI (at least 1) stays behind. |
| BR-33 | If no target qualifies, the fleet waits in orbit and keeps growing. |

### CHAOTIC

| ID | Rule |
|----|------|
| BR-40 | Production: repeatedly picks one item at random from PDU, FP, OP, RP, FY, TY, FI and TR, and builds one if it can be afforded, until nothing can be afforded. |
| BR-41 | Flights: for each planet with ships in orbit, a 50 % chance of doing nothing; otherwise a random share of the FI and TR flies to one random planet. |

---

## Tests

- [ ] Main Flow covered (steps 1–5)
- [ ] AF-1 covered
- [ ] BR-01 … BR-07 covered
- [ ] Each strategy covered: CLASSIC (BR-10, BR-11), DEFENSIVE (BR-20 … BR-22), AGGRESSIVE (BR-30 … BR-33), CHAOTIC (BR-40, BR-41)
- [ ] Same seed → same neutral decisions (reproducibility)

---

## UI Surface

- No UI of its own. The GM's evaluation summary (UC-021) lists neutral fleet launches and warnings from AF-1.

| Page | Access |
|------|--------|
| (part of the evaluation summary) | Game master of the game |
