# UC-024: Game Master Handles Missed Turns, Resignations and Stand-by Replacements

> Players who miss turns or resign are removed, and their seat is offered to the next stand-by player. Rulebook §1.5, §3.3, §5.1.

---

**Goal:** As a game master, I want to replace inactive or resigning players with stand-by players so that the game keeps eight active empires for as long as possible.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master of the game
- **Secondary actors:** Resigning player; stand-by player

---

## Preconditions

- Game is ACTIVE.
- For the GM's actions: user is the game master of the game (Game.game_master_user_id).

---

## Trigger

One of: an evaluation records an NMR (UC-021 step 1); a player clicks "Leave game"; the GM opens the players page.

---

## Main Flow

1. On an NMR, System increments Empire.consecutive_nmr and publishes "No moves received from (ruler name)". When a player submits, the counter resets to 0.
2. When consecutive_nmr reaches 2, System marks the seat as a candidate for replacement and notifies the GM.
3. Actor (GM) confirms the removal; System sets the Empire to VACANT, unlinks the user and publishes a player-change news item.
4. System proposes the first stand-by player who does not already play in this game.
5. The stand-by player sees the offer with the current situation (the latest report of the empire) and accepts.
6. System links the user to the Empire, sets it to ACTIVE, resets consecutive_nmr, marks the waiting entry ASSIGNED, and publishes a news item about the new ruler.

---

## Alternative Flows

### AF-1: Player resigns

**Branches from:** Trigger
**Condition:** Player clicks "Leave game" and confirms.

1. System sets the Empire to RESIGNED → VACANT and notifies the GM.
2. Continues with Main Flow step 4.

### AF-2: Stand-by player declines

**Branches from:** Main Flow step 5
**Condition:** Stand-by player declines.

1. System puts that player back at the end of the stand-by list and proposes the next one.
2. Returns to Main Flow step 4.

### AF-3: Stand-by list empty

**Branches from:** Main Flow step 4
**Condition:** No suitable stand-by player.

1. The empire stays VACANT; during evaluation it is treated like an NMR (no orders). Its planets and fleets remain.
2. Use case ends.

---

## Postconditions

- **On success:** The seat is held by a new active player who sees the full empire history.
- **On failure:** The seat stays VACANT.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Two missed turns in a row mean the player is no longer interested in the game. |
| BR-02 | A player can leave at any time without giving a reason. |
| BR-03 | Stand-by players have no say in which game or seat they get. |
| BR-04 | A stand-by player is never placed in a game they already play in or run as its game master. |
| BR-05 | Without orders, nothing is built and nothing moves except ships already in transit; PV stays the same. |
| BR-06 | The game master can never take over an empire of their own game. |
| BR-07 | When the admin disables a player's account, the empire stays in the game and counts as NMR every turn until the GM hands it to another user. |

---

## Tests

- [ ] Main Flow covered (steps 1–6)
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-05 covered

---

## UI Surface

- GM players page: seats with user, status, NMR counter, "Remove" and "Offer to stand-by" actions.
- Player: "Leave game" action with confirmation; stand-by offer dialog (accept / decline).

| Page | Access |
|------|--------|
| Game players | Game master of the game |
| Stand-by offer | Authenticated (offered player) |
