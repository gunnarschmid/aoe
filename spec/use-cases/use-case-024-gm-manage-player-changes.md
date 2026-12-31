# UC-024: Game Master Handles Missed Turns, Resignations and Stand-by Replacements

> Players who miss turns or resign are removed, and their seat is offered to the next stand-by player. Rulebook §1.5, §3.3, §5.1.

---

**Goal:** As a game master, I want to replace inactive or resigning players with stand-by players so that the game keeps eight active empires for as long as possible.

**Status:** Implemented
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

### AF-4: Offer not answered in time

**Branches from:** Main Flow step 5
**Condition:** The stand-by player has not accepted or declined within 7 days of the offer (BR-08).

1. System withdraws the offer and moves the entry to the end of the stand-by list, as in AF-2.
2. System emails the player that the offer has expired.
3. System offers the seat to the next eligible stand-by player (Main Flow step 4), or continues with AF-3 and emails the GM.
4. Use case ends.

### AF-5: Game master withdraws an offer

**Branches from:** Main Flow step 5
**Condition:** The GM clicks "Withdraw offer" at a vacant seat with an open offer and confirms.

1. System withdraws the offer and moves the entry to the end of the stand-by list, as in AF-2.
2. System emails the player that the game master has withdrawn the offer.
3. System offers the seat to the next eligible stand-by player (Main Flow step 4), or continues with AF-3.
4. System shows "Offer withdrawn. The seat is offered to the next stand-by player." or "Offer withdrawn. No stand-by player is available. The seat stays vacant."
5. Use case ends.

### AF-6: Offered player's account disabled

**Branches from:** Main Flow step 5
**Condition:** The admin disables the account of the player the seat is offered to (UC-032).

1. System withdraws the offer at once; the entry keeps its place on the stand-by list (UC-032 BR-04).
2. System offers the seat to the next eligible stand-by player, or continues with AF-3 and emails the GM.
3. Use case ends.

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
| BR-08 | An offer is open for 7 days. The player sees the time by which to answer; an expired offer can no longer be accepted. |

---

## Tests

Test class: `UC024GmManagePlayerChanges`; NMR counting and BR-05 (no orders: nothing built or moved) are also covered in `UC021SystemEvaluateTurn`.

- [x] Main Flow covered (steps 1–6)
- [x] AF-1 … AF-6 covered
- [x] BR-01 … BR-08 covered (BR-03: the player only accepts or declines what the system offers)

Decisions where the rules are silent (2026-12-23):

- A seat that is given up or taken away becomes VACANT at once; RESIGNED is not used for it ("RESIGNED → VACANT" in AF-1). The user is unlinked, so the game leaves their dashboard and reports. Their unsubmitted orders of the open turn are dropped; press and messages already written stay.
- The GM may remove a player who missed 2 turns in a row, or whose account is disabled (BR-07), at any time except while the turn is being evaluated. The GM gets one email when a player reaches 2 missed turns.
- The offer goes to the first WAITING stand-by entry whose user is enabled, is not the admin, neither plays in nor runs the game (BR-04, BR-06), has no other open offer, and never left or lost a seat in this game (SeatDeparture). The offer is stored on the Empire (offered_entry_id, offered_at) and the player hears by email; they see it on their start page with the empire's situation at the end of the latest evaluated turn (planets, ships, PP, GNP position), not the full report.
- Accepting links the user, sets ACTIVE, resets the NMR count and marks the stand-by entry ASSIGNED. The new player can give orders for the open turn at once and sees all earlier reports. The empire keeps its ruler and empire names; the player can rename them with special orders (UC-017).
- Declining (AF-2) moves the entry to the end of the stand-by list and offers the seat to the next eligible player other than the one who declined. Leaving the stand-by list with an open offer passes it on the same way.
- (2026-12-24) Offers expire after 7 days (AF-4, BR-08); an hourly job passes them on. Until the job runs, an expired offer is no longer shown and cannot be accepted. The GM can also withdraw an offer (AF-5), and disabling the offered player's account passes it on at once (AF-6).
- Without an eligible stand-by player (AF-3) the GM is told by email and can use "Offer to stand-by" on the game page later.
- News about player changes go into the Galactic Media of the latest evaluated turn, like the GM's schedule notes (UC-020).

---

## UI Surface

- GM players page: seats with user, status, NMR counter, "Remove", "Offer to stand-by" and "Withdraw offer" (with confirmation) actions.
- Player: "Leave game" on the game's card on the start page, for running games the player still rules, with confirmation (moved from the order sheet on 2026-12-31); stand-by offer card (accept / decline) with "Answer by <date>".

| Page | Access |
|------|--------|
| Game players (`/games/{gameNumber}/admin`, the Empires table) | Game master of the game (the admin reads only) |
| Stand-by offer (start page `/`) | Authenticated (offered player) |
| Leave game (game card on the start page `/`) | Authenticated player (own empire) |
