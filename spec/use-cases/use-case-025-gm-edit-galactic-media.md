# UC-025: Game Master Edits the Galactic Media

> The GM reviews the system news and player press of a turn, adds editorial messages, and can reject inappropriate press or names. Rulebook §5.1, §6.33.

---

**Goal:** As a game master, I want to review and add to the Galactic Media before it is published so that the game's public news is complete and appropriate.

**Status:** Implemented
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

Test class: `UC025GmEditGalacticMedia`.

- [x] Main Flow covered (steps 1–5)
- [x] AF-1, AF-2 covered
- [x] BR-01 … BR-04 covered

Decisions where the rules are silent (2026-12-23):

- Reports are published as soon as a turn is evaluated, so the editor works on the open turn: its editorials and the GM's review of press and names go out with that turn's report. System news of the open turn only arise at its evaluation; the editor shows the items published with the last report instead, each with "Comment", which starts an editorial quoting it (BR-01). System news can't be removed.
- Editorials (at most 2000 characters) are queued as PENDING NewsItems with source GAME_MASTER and an optional recipient empire (BR-02). The GM can remove them until the evaluation, which publishes them with the player press.
- Rejecting press needs a reason (at most 255 characters). The author gets an email and a warning on the order sheet; the other players see nothing. If the author changes the text or signature, the press is reviewed again (PENDING). The GM can also accept it again.
- Rejecting a name (RenameOrder.rejected) needs no reason. The evaluation skips it, so the previous name stays, and the player sees a warning on the order sheet. Ordering a different name clears the rejection.
- Nothing can be changed while the turn is being evaluated. The admin sees the editor read-only (UC-011 BR-09).

---

## UI Surface

- Galactic Media editor: list of queued items by category, editorial composer, accept/reject actions on press and names.

| Page | Access |
|------|--------|
| Galactic Media editor (`/games/{gameNumber}/media`, linked from the game page) | Game master of the game (the admin reads only) |
