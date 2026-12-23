# UC-019: Player Votes (Game Length, Extension, Abort, Rule Questions)

> Players vote on the game length, on extensions, on ending the game early, and on rule questions. Rulebook §0.5, §2.1, §2.3, §3.2, §6.3.

---

**Goal:** As a player, I want to vote on game-level decisions so that the group decides how long and under which rules we play.

**Status:** Implemented
**Date:** 2026-12-22

> Built with UC-006 (the Votes section), UC-021 (closing GAME_LENGTH and RULE_QUESTION votes) and UC-019 itself (extension and abort requests and votes, the GM's tie-break). Ballots are VoteBallot rows; the sheet's game_length_vote column is not used.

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

Test class: `UC019PlayerVote`; closing GAME_LENGTH and RULE_QUESTION votes is also covered in `UC021SystemEvaluateTurn`.

- [x] Main Flow covered (steps 1–6): steps 1–4 and 5–6 for EXTENSION, ABORT and tied RULE_QUESTION votes in `UC019PlayerVote`, steps 5–6 for GAME_LENGTH and RULE_QUESTION in `UC021SystemEvaluateTurn`
- [x] AF-1, AF-2, AF-3 covered
- [x] BR-01 … BR-05 covered; BR-06 holds by design (see below)

Decisions where the rules are silent (2026-12-23):

- A request is a Vote with opened_in_turn = the turn it was made in. The evaluation of that turn announces it in the Galactic Media (the system does this for the GM until UC-025), players vote in the next turn, and it closes at that turn's evaluation. Only one EXTENSION and one ABORT vote can be pending at a time, and a request cannot be taken back. The requester is not named.
- Extensions can be requested once the game length is decided (from turn 2). "Simple majority votes 0" means more than half of the ballots cast; a tie extends the game. A vote that cannot add turns because the game already lasts 30 turns says so in the Galactic Media.
- ABORT needs yes votes from more than half of the empires still ACTIVE at the evaluation; not voting counts as no. The game then ends with MAJORITY_ABORT and the best GNP (lowest average rank) wins, as in UC-023 AF-3.
- As for all orders, only ballots on submitted sheets count: a draft is NMR (UC-006 BR-06).
- A tied RULE_QUESTION (at least one ballot) closes without a result and the official rule applies until the GM decides on the turn page ("Accept rule" / "Keep official rule"). The decision is stored as a RuleVariant and announced in the Galactic Media of the latest report. With no ballots at all the official rule stays without a GM decision.
- BR-06: the only rule changes for a running game are RULE_QUESTION votes, which the players decide; a "no" majority is the veto. The GM cannot change rules any other way.

---

## UI Surface

- Votes section: one card per open vote with a number input or a yes/no choice; buttons "Request extension" and "Propose ending the game".

| Page | Access |
|------|--------|
| Order sheet – Votes (`/games/{gameNumber}/orders`, tab "Votes") | Authenticated player (own empire, open turn) |
| Turn management – Tied rule questions (`/games/{gameNumber}/turn`) | The game's GM (the admin reads only) |
