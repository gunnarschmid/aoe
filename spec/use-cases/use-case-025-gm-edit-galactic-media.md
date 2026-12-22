# UC-025: Game Master Edits the Galactic Media

> The GM reviews the system news and player press of a turn, adds editorial messages, and can reject inappropriate press or names. Rulebook §5.1, §6.33.

---

**Goal:** As a game master, I want to review and add to the Galactic Media before it is published so that the game's public news is complete and appropriate.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master of the game

---

## Preconditions

- User is the game master of the game (Game.game_master_user_id).
- Game is ACTIVE.

---

## Trigger

GM opens the Galactic Media editor of the current or the upcoming turn.

---

## Main Flow

1. System lists the queued items: system news (revolts, revolutions, ownership changes, shortages, NMR, player changes, votes) and player press, with the hidden author shown to the GM.
2. Actor writes an editorial item, either to all empires or to one empire.
3. System stores it as a NewsItem with source GAME_MASTER.
4. Actor reviews the player press and new names.
5. System publishes all accepted items with the next turn report.

---

## Alternative Flows

### AF-1: Reject press

**Branches from:** Main Flow step 4
**Condition:** Press breaks the rules (pictures, more than 8 lines, another player's name as signature, bad taste).

1. Actor rejects the item with a short reason; System informs the author privately.
2. Returns to Main Flow step 4.

### AF-2: Reject a name

**Branches from:** Main Flow step 4
**Condition:** A ruler, empire or planet name is in bad taste.

1. Actor rejects it without having to give a reason; System keeps the previous name.
2. Returns to Main Flow step 4.

---

## Postconditions

- **On success:** The Galactic Media of the turn holds the system news, GM editorials and accepted press.
- **On failure:** Nothing is published until the GM finishes or evaluation publishes the defaults.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | System news items are generated automatically and cannot be deleted, only commented on. |
| BR-02 | The GM may address an editorial to all empires or to a single empire. |
| BR-03 | Authors of player press stay anonymous to the other players. |
| BR-04 | If the GM does nothing, the press is published unchanged at evaluation. |

---

## Tests

- [ ] Main Flow covered (steps 1–5)
- [ ] AF-1, AF-2 covered
- [ ] BR-01 … BR-04 covered

---

## UI Surface

- Galactic Media editor: list of queued items by category, editorial composer, accept/reject actions on press and names.

| Page | Access |
|------|--------|
| Galactic Media editor | Game master of the game |
