# UC-022: System Resolves Space Combat and Landing Attempts

> Fighters fight over a planet; if the attackers win air superiority, their transporters try to land against the PDU. Rulebook §0.4, §4.8, §6.22–§6.25, §7.7–§7.8.

---

**Goal:** As a player, I want combat to be resolved by the published formulas so that the outcome of my attack or defence is fair and traceable.

**Status:** Implemented (2026-12-23, as part of UC-021; the pre-emptive rename with UC-017)
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Evaluation engine (called from UC-021 step 9)

---

## Preconditions

- Movement, production, revolts and growth of the turn are done.

---

## Trigger

For each planet, after movement there are fleets of empires other than the owner in its orbit.

---

## Main Flow

1. System classifies each fleet in orbit by its effective PV to the planet owner: PV = 0 → **attacker**, PV = 2 or owner → **defender**, PV = 1 → **observer**. To neutral planets every empire has PV = 0.
2. If there is no attacker, System writes a scouting report (fleet strengths and planet defence) for all present parties and stops for this planet.
3. System sets aside 1 escort FI per 5 TR (or part of 5) for each party; escorts do not fight actively.
4. System computes AF and DF (active FI of all attackers / defenders) and the combat strengths: per party `FI × FM%`; the owner's FI are also multiplied by PM% if PM% > 100. AS = sum of attackers, DS = sum of defenders.
5. The higher strength wins; on a tie the defenders win. AD = higher/lower, capped at 2.5.
6. System computes losses for every attacker j against every defender i:
   - Aj loses `INT(0.5 × (DF(Vi) × FM%(Vi) / 100 / AD) × AF(Aj) / AF)`
   - Vi loses `INT(0.5 × (AF(Aj) × FM%(Aj) / 100 / AD) × DF(Vi) / DF)`
   If losses are more than the active FI, escort FI are destroyed as well.
7. The losing side loses all its TR; its surviving FI (escorts included) flee to their home planet (distance + 1 turn).
8. If the attackers won and have TR, System runs the **landing attempt**: AS = AT × TM% × AD, DS = PDU × PM%.
   - Aj loses TR: `INT((PDU × PM% / 100) × AT(Aj) / AT)`
   - Aj destroys PDU: `INT(AT(Aj) × TM%(Aj) × AD / 100)` (never more than exist)
9. If AS > DS, the planet is conquered: the attacker with the most TR takes it (tie: higher TM%, then higher AF, then lot), PM% drops to 50, and a pre-emptive rename is applied.
10. If DS ≥ AS, the landing is repelled and the population revolts: a random 0 … HD PDU are destroyed (using the updated HD); if none are left, the planet becomes neutral.
11. System updates FM% and TM% (UC-022 BR-05) and writes the CombatReport with one CombatParticipant per empire.

---

## Alternative Flows

### AF-1: Several attackers with mixed alliances

**Branches from:** Main Flow step 1
**Condition:** Two empires allied with each other but with different PV to the owner.

1. They fight on opposite sides; their PV to each other is irrelevant.

### AF-2: Owner has no ships

**Branches from:** Main Flow step 4
**Condition:** No defender FI (DF = 0).

1. Attackers win air superiority without losses; continue with step 8 using AD = 2.5.

---

## Postconditions

- **On success:** Fleets, PDU, planet ownership, PM%, FM% and TM% are updated; a combat report is visible to every present party.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only FI take part in space combat; only TR take part in landing. |
| BR-02 | Ships built this turn take part in defending their planet. |
| BR-03 | PM% below 100 is ignored in space combat. |
| BR-04 | TR of different attackers may hit the same PDU more than once. |
| BR-09 | Landing losses come only from the two formulas in step 8. Each attacker loses at most the TR it brought; the total PDU destroyed is the sum over all attackers, capped at the PDU present. The defender loses only PDU, and PM% drops by 1 per PDU destroyed if the planet holds (§4.42). No FI, factories, yards or goods are lost in a landing. |
| BR-05 | FM% −1 per own FI lost, +1 per enemy FI destroyed, +1 per space combat won, −1 per one lost; TM% −1 per TR lost, +1 per PDU destroyed. Both stay within 50–150. |
| BR-06 | A planet without a fighting fleet loses air superiority (§7.8). |
| BR-07 | Ownership changes are published in the Galactic Media as "(planet name) falls to (ruler name)". |
| BR-08 | The combat report lists the planet, owner, PDU, AS/AF, DS/DF, landing AS/DS, and per empire: stance (attacks / is neutral / defends), FI, TR, (−FI), (−TR), fled ships, and the result for the planet, which matches the Galactic Media (BR-07): it stays with its owner, it is conquered by the new owner (the neutrals included), or, after a repelled landing, the population revolts and it breaks away to the neutrals. |

---

## Tests

Test class: `UC022SystemResolveCombat` (formulas worked out by hand on `Battle`, and fights inside an evaluation).

- [x] Main Flow steps 1–11 covered; the pre-emptive rename (step 9) in `UC017PlayerSpecialOrders`
- [x] AF-1, AF-2 covered
- [x] BR-01 … BR-09 covered (BR-07 and BR-08 with the evaluation; the report is shown by UC-012)
- [x] Rulebook example: 1 TR at TM% 150 and AD 2.5 destroys 3 PDU (int 3.75).

Notes: AD is kept as an exact fraction, so INT() never rounds a whole number down. Without active defender FI the attackers win (AF-2); without active attacker FI the defenders win. If both sides have no active FI, the attackers hold the orbit. The step 6 formulas give the losses per pair; FI beyond the active ones are escorts and are hit last. Where surviving ships flee is in UC-021 under "Decisions".

---

## UI Surface

- Combat report block in the turn report (UC-012); no page of its own.

| Page | Access |
|------|--------|
| (part of Turn report) | Participating players |
