# UC-011: Game Master Sets Up a New Game (Turn 0)

> The GM opens a new game from the waiting list, assigns the eight seats and generates the starting position ("Auswertung Runde 0"). Rulebook §0.1, §3.2, §8. Replaces UC-002 (superseded).

---

**Goal:** As a game master, I want to create a game from eight waiting players so that each receives their starting position and can submit the first turn.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master (ADMIN)
- **Secondary actors:** Players on the NEW_GAME waiting list

---

## Preconditions

- User has the ADMIN role.
- At least eight WAITING entries exist on the NEW_GAME list.
- Reference data (PlanetTemplate, PlanetDistance) is loaded.

---

## Trigger

GM clicks "Create game" on the game administration page.

---

## Main Flow

1. System proposes the first eight players of the NEW_GAME list.
2. Actor confirms or swaps players, and enters a game name, the first deadline (ZAT) and the neutral planet strategy (UC-026; default CLASSIC).
3. System assigns home planets 1–8 by honouring preferences in list order; conflicts and empty slots are decided by lot.
4. System creates the Game with the next game_number, status ACTIVE and current_turn_number 0.
5. System creates eight Empires (player_number = home planet number) and marks the waiting entries ASSIGNED.
6. System creates Turn 0 (EVALUATED) and Turn 1 (OPEN, with the deadline).
7. System copies all 40 PlanetTemplates into PlanetTurnStates for Turn 0: planets 1–8 owned by their empire, 9–16 owned by empires 1–8 as origin colonies, 17–40 neutral. Each planet's `gip_high_water` is set to its starting GIP, and each neutral planet gets its strategy (UC-026).
8. System creates the EmpireTurnStates for Turn 0: home planet = player number, PP 0, FM% 100, TM% 100, and default ruler names.
9. System creates PoliticalRelations for Turn 0 with every pair at 1.
10. System creates an initial fleet in orbit for every planet that has initial FI/TR.
11. System opens the GAME_LENGTH vote (10–30) and publishes a Galactic Media item that reminds players of it.
12. System shows the game page; all eight players can now see their Turn 0 report (UC-012).

---

## Alternative Flows

### AF-1: Not enough players

**Branches from:** Main Flow step 1
**Condition:** Fewer than eight WAITING entries.

1. System disables "Create game" and shows how many players are missing.
2. Use case ends.

### AF-2: Deadline in the past

**Branches from:** Main Flow step 2
**Condition:** The deadline is not in the future.

1. System shows a validation error.
2. Returns to Main Flow step 2.

### AF-3: Additional rule questions

**Branches from:** Main Flow step 11
**Condition:** GM adds further questions (e.g. deadline rhythm, rule deviations).

1. System creates one RULE_QUESTION vote per question.
2. Returns to Main Flow step 12.

---

## Postconditions

- **On success:** An ACTIVE game with 8 empires, a complete Turn 0 snapshot and an OPEN Turn 1 exists.
- **On failure:** Nothing is created; waiting entries are unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | A game always starts with exactly 8 empires. |
| BR-02 | Game numbers are unique and sequential. |
| BR-03 | Every planet starts with 3 FP, 3 OP, 3 RP, 30 FUEL, 30 ORE, 30 RARE, 6 FY and 3 TY, plus its individual A, PR, PDU, FI and TR from the planet table. |
| BR-04 | Home planets start with PM% 150; all other planets start with PM% 100. |
| BR-05 | All PVs between empires start at 1; PV to neutral is 0 and cannot be changed. |
| BR-06 | Players' identities are visible only to the GM; other players see only ruler names. |

---

## Tests

- [ ] Main Flow covered (steps 1–12)
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-06 covered

---

## UI Surface

- Create-game dialog: proposed players (swappable), name, first deadline, optional rule questions.
- Game administration page: list of games with number, status and current turn.

| Page | Access |
|------|--------|
| Game administration | Admin |
