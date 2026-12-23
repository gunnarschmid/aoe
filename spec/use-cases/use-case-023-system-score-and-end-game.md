# UC-023: System Computes GNP Ranking and Checks the End of the Game

> After each turn the GNP table is computed and the victory conditions are checked. Rulebook §0.5, §2, §4.5, §7.10–§7.11. Refines UC-003.

---

**Goal:** As a player, I want to see the ranking and have the game end automatically when someone has won so that the result is clear and recorded in the Hall of Fame.

**Status:** Pending (implemented 2026-12-23 as part of UC-021, except AF-3 for a passed ABORT vote, which needs ABORT votes from UC-019)
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Evaluation engine (called from UC-021 step 11)
- **Secondary actors:** Game Master (may also end a game manually)

---

## Preconditions

- Combat and cargo unloading of the turn are done.

---

## Trigger

UC-021 reaches step 11, or an ABORT vote passes (UC-019).

---

## Main Flow

1. For each active empire, System totals the 12 categories: planets, FP, OP, RP, FY, TY, PDU, SP, FI, TR, GIP and PP (ships and goods in cargo shipments are not counted).
2. For each category, System ranks the empires (most = 1); tied empires share a rank.
3. System computes GNP = average of the 12 ranks and orders the empires (lowest GNP first), then stores GnpEntries.
4. System marks as ELIMINATED any empire that has no planets and no TR left, and publishes this.
5. System checks for a **planet victory**: one empire has more than 13 planets, or has held at least 13 planets for one full turn.
6. System checks for a **turn limit**: the current turn number has reached planned_turn_count.
7. If neither applies, the game continues.

---

## Alternative Flows

### AF-1: Planet victory

**Branches from:** Main Flow step 5
**Condition:** The planet victory condition is met.

1. System ends the game with end_reason PLANET_VICTORY and that empire as winner.
2. Continues with AF-4.

### AF-2: Turn limit reached

**Branches from:** Main Flow step 6
**Condition:** The turn limit is reached.

1. System ends the game with end_reason TURN_LIMIT; the GNP leader wins.
2. Continues with AF-4.

### AF-3: Majority abort or last empire standing

**Branches from:** Trigger / Main Flow step 4
**Condition:** An ABORT vote passed, or only one empire is left.

1. System ends the game with end_reason MAJORITY_ABORT; the GNP leader wins.
2. Continues with AF-4.

### AF-4: Game end

1. System sets the Game to ENDED with ended_at, end_reason and winner, publishes the final standings in the Galactic Media, and creates a HallOfFameEntry for each player (rank and GNP).
2. Use case ends.

---

## Postconditions

- **On success:** The GNP table for the turn exists; the game is ENDED if a condition was met.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | GNP is the average of the 12 category ranks; the best possible value is 1. Example: eleven 1st places and one 3rd place give 14/12 ≈ 1.16. |
| BR-02 | A planet victory always ranks above a GNP victory. |
| BR-03 | An empire is out when it has lost its last planet and its last TR (FI alone cannot conquer). |
| BR-04 | Only empires still in the game at the end can win. |
| BR-05 | planned_turn_count stays secret until the game ends. |
| BR-06 | The GNP table is visible to all players; the raw values behind the ranks are visible only to their owner. |

---

## Tests

Covered in `UC021SystemEvaluateTurn` (GNP ranking itself since UC-011 and UC-012).

- [x] Main Flow steps 1–7 covered (eliminated empires keep no FI and get no later snapshot)
- [x] AF-1, AF-2, AF-4 covered; AF-3 for the last empire standing
- [ ] AF-3 for a passed ABORT vote: comes with UC-019 AF-1/AF-2
- [x] BR-01 … BR-04 covered; BR-05 (the length is announced only as decided) and BR-06 (UC-012)

The final standings are a Galactic Media item of the new category GAME_END. The Hall of Fame ranks the winner first, then the other empires still in the game by GNP, then the eliminated ones; final_gnp is each empire's last GNP. The game page shows how the game ended and who won.

---

## UI Surface

- GNP table in the turn report (UC-012).
- Final standings page of an ended game.
- Hall of Fame page: all players of all games with their final GNP.

| Page | Access |
|------|--------|
| Final standings | Authenticated |
| Hall of Fame | Authenticated |
