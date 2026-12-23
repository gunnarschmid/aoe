# UC-019: Player Votes (Game Length, Extension, Abort, Rule Questions)

> Players vote on the game length, on extensions, on ending the game early, and on rule questions. Rulebook §0.5, §2.1, §2.3, §3.2, §6.3.

---

**Goal:** As a player, I want to vote on game-level decisions so that the group decides how long and under which rules we play.

**Status:** Pending
**Date:** 2026-12-22

> Built so far with UC-006: the Votes section of the order sheet (Main Flow steps 1–4 and AF-3 for GAME_LENGTH and RULE_QUESTION votes; ballots are VoteBallot rows, the sheet's game_length_vote column is not used). Built with UC-021: closing GAME_LENGTH and RULE_QUESTION votes at evaluation (steps 5–6, BR-01, BR-05 without the GM's tie-break: a tie keeps the official rule). Open: EXTENSION and ABORT votes (AF-1, AF-2, BR-02 … BR-04, BR-06) and the GM's tie-break.

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)
- **Secondary actors:** Game Master (opens votes, decides ties)

---

## Preconditions

- Game is ACTIVE and the current Turn is OPEN.
- At least one Vote is OPEN.

---

## Trigger

Player opens the "Votes" section of the order sheet.

---

## Main Flow

1. System lists the open votes with their question and the allowed value range.
2. Actor enters a value for each vote.
3. Actor saves the draft.
4. System stores one VoteBallot per vote.
5. At evaluation, System closes the vote and computes the result (see business rules).
6. System publishes the result in the Galactic Media (for extensions: only that the game was extended, not by how much).

---

## Alternative Flows

### AF-1: Player requests an extension

**Branches from:** Main Flow step 1
**Condition:** Actor clicks "Request extension".

1. System creates an EXTENSION request; the GM publishes it, and next turn an EXTENSION vote (0–10) opens.
2. Use case ends.

### AF-2: Player proposes an abort

**Branches from:** Main Flow step 1
**Condition:** At least one empire is already eliminated or resigned, and the actor clicks "Propose ending the game".

1. System opens an ABORT vote (yes/no) for all remaining empires next turn.
2. Use case ends.

### AF-3: No ballot

**Branches from:** Main Flow step 5
**Condition:** A player did not vote.

1. The player's vote is not counted.
2. Continues with Main Flow step 6.

---

## Postconditions

- **On success:** Ballots are stored; after evaluation the vote is CLOSED with a result.
- **On failure:** No ballot is stored.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | GAME_LENGTH: every player gives 10–30 with the first orders; planned_turn_count = integer average. It stays secret. |
| BR-02 | EXTENSION: values 0–10. If the simple majority votes 0, the request is rejected; otherwise the integer average of the values > 0 is added to planned_turn_count. |
| BR-03 | The game can never be extended past turn 30. |
| BR-04 | ABORT: only when at least one empire is out. A simple majority of the remaining empires ends the game; the GNP leader wins (UC-023). |
| BR-05 | RULE_QUESTION: a simple majority decides; the GM breaks ties. The result is stored as a RuleVariant. |
| BR-06 | Rule changes for a running game can be vetoed by its players. |

---

## Tests

- [ ] Main Flow covered (steps 1–6) — steps 1–4 in `UC019PlayerVote`, steps 5–6 for GAME_LENGTH and RULE_QUESTION in `UC021SystemEvaluateTurn`
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-06 covered

---

## UI Surface

- Votes section: one card per open vote with a number input or a yes/no choice; buttons "Request extension" and "Propose ending the game".

| Page | Access |
|------|--------|
| Order sheet – Votes | Authenticated player (own empire, open turn) |
