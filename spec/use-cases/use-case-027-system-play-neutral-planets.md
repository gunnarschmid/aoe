# UC-027: System Plays the Neutral Planets

> During each evaluation, the system decides production and fleet movements for every neutral planet according to its assigned strategy. Rulebook §0.1, §7.3, §7.4, §7.6. Called from [UC-021](use-case-021-system-evaluate-turn.md) steps 4 and 5.

---

**Goal:** As a player, I want neutral planets to act by a known, consistent behaviour so that they are a predictable part of the game's challenge.

**Status:** Implemented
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
| BR-06 | Strategies know no more than a player of the neutral side could (2026-12-23). They see their own planet in full (stocks, plants, yards, PDU, HD, PM%, ships in orbit). Of every other planet they see only its number, name and owner, which are public through the home planets and the Galactic Media, plus the distances. They also see its strength as the neutrals last saw it: from the latest combat report at that planet that neutral ships or a neutral planet took part in, the fighters left after the fight on the side now holding the planet, and the PDU the report showed. Without such a report, or when the planet has changed hands since, it is the planet's starting FI and PDU from the planet table. Every random choice uses the evaluation's seeded random source (UC-021 BR-04). |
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
| BR-31 | Target choice: among empire-owned planets at distance D or D+1, the one where the planet's fleet has the best chance of winning. Attack strength is FI × 100; the defence is estimated from what the neutrals know (BR-06) as the known FI × 100 (FM% and PM% are unknown, so 100 % is assumed). |
| BR-32 | Launch: the planet sends its fleet only if its attack strength is at least 1.5 × the estimated defence, and its TR can beat the known PDU (TR × 100 × 1.5 > PDU × 100). A garrison of 25 % of its FI (at least 1) stays behind. |
| BR-33 | If no target qualifies, the fleet waits in orbit and keeps growing. |

### CHAOTIC

| ID | Rule |
|----|------|
| BR-40 | Production: repeatedly picks one item at random from PDU, FP, OP, RP, FY, TY, FI and TR, and builds one if it can be afforded, until nothing can be afforded. |
| BR-41 | Flights: for each planet with ships in orbit, a 50 % chance of doing nothing; otherwise a random share of the FI and TR flies to one random planet. |

---

## Tests

Test class: `UC027SystemPlayNeutralPlanets`. The evaluation is tested with a scripted test strategy (which also shows BR-07); the four strategies on hand-made planets.

- [x] Main Flow covered (steps 1–5)
- [x] AF-1 covered
- [x] BR-01, BR-02, BR-04, BR-06 (what the neutrals may know, their combat memory, reproducibility), BR-07 covered; BR-03 and BR-05 hold by construction (neutral planets have no empire state, cargo or relations; a strategy only gets its own planet in full)
- [x] Each strategy covered: CLASSIC (BR-10, BR-11), DEFENSIVE (BR-20, BR-21; BR-22 is this deviation itself), AGGRESSIVE (BR-30 … BR-33), CHAOTIC (BR-40, BR-41)
- [x] Same seed → same neutral decisions (reproducibility)

Decisions where the rules are silent (2026-12-23):

- Neutral flights are launched after the players' flights in the movement phase and see the orbits as they are then; neutral production runs after the players' production. A flight takes distance + 1 turns, like a player's.
- Strategies plan within the planet's budget (A, stock, the yards there are now), so their plans are built in full despite the fixed build order of UC-013 BR-05.
- The neutral planets draw from their own stream, seeded from the turn's seed, so their choices don't change the dice of combat and revolts (BR-06).
- CLASSIC (BR-10) spends the remaining A one item at a time in the order FY, FP, OP, RP, round after round.
- DEFENSIVE (BR-20) builds PDU only beyond HD, since PDU up to HD come free (BR-04). Its factories come in groups of 1 FP, 1 OP and 3 RP, so the rest of the A goes on FY.
- AGGRESSIVE: TY up to one per three FY (rounded up). Factories come in groups of 5 FP, 6 OP and 10 RP, the fuel, ore and rare elements that 3 FI and 1 TR need. D is the distance to the nearest empire planet. The garrison is a quarter of the FI, rounded up, at least 1; all TR fly. "Best chance" is attack ÷ defence, then the nearer planet, then the lower number.
- CHAOTIC (BR-40) draws only among the items it can still afford, which gives the same choices as drawing from all and skipping the others.
- AF-1: an unknown strategy key plays CLASSIC. The GM sees each neutral launch and every warning in "Last evaluation" on the turn page (`GameTurn.neutral_notes`). Players only see the fleets when they arrive.

---

## UI Surface

- No UI of its own. The GM's evaluation summary (UC-021) lists neutral fleet launches and warnings from AF-1.

| Page | Access |
|------|--------|
| (part of the evaluation summary) | Game master of the game |
