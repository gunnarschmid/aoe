# UC-006: Player Submits (and Revises) Their Orders for a Turn

> A player submits the order sheet for the current turn and may revise it until the deadline (ZAT). Rulebook §1.6, §4.1, §4.2. The individual order sections are UC-013 to UC-019.

---

**Goal:** As a player, I want to submit my orders for the turn and still be able to change them until the deadline so that I can react to negotiations and news up to the last moment.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)

---

## Preconditions

- User is authenticated and owns an ACTIVE Empire in the game.
- Game is ACTIVE and the current Turn is OPEN; its deadline has not passed.

---

## Trigger

Player clicks "Submit orders" on the order sheet. The sheet is opened from the turn report ("Orders for turn N", UC-005 step 6).

---

## Main Flow

1. System shows a summary of the order sheet: production, flights, cargo, diplomacy, special orders, press and messages, votes. Warnings and errors from the sections (e.g. over budget, PDU < HD) are listed under their section. Each section use case (UC-013 to UC-019) adds its own check; a section not built yet shows "Not available yet".
2. Actor reviews the summary and confirms.
3. System validates the order sheet (BR-02).
4. System sets the OrderSheet to SUBMITTED and records submitted_at (server time).
5. System resets the empire's consecutive_nmr to 0.
6. System shows "Orders submitted. You can change them until (deadline)." The GM's turn view (UC-020) shows the empire as submitted once it exists.

---

## Alternative Flows

### AF-1: Validation error

**Branches from:** Main Flow step 3
**Condition:** The sheet has blocking errors (e.g. PP spending above available PP, a PV step larger than 1, more ships ordered than in orbit, press longer than 8 lines).

1. System lists the errors with links to the sections.
2. Actor corrects them.
3. Returns to Main Flow step 1.

### AF-2: Revise submitted orders

**Branches from:** after Main Flow step 6
**Condition:** Actor opens a SUBMITTED order sheet before the deadline and changes any order.

1. System saves the change; the sheet stays SUBMITTED and submitted_at is updated to the time of the latest change.
2. System shows "Orders updated." (Changes to a draft are saved at once without a message; the section says "Every change is saved at once.")
3. Use case ends.

### AF-3: Withdraw submission

**Branches from:** after Main Flow step 6
**Condition:** Actor clicks "Withdraw submission" before the deadline.

1. System sets the sheet back to DRAFT and shows "Submission withdrawn. Submit again before the deadline, or your empire counts as not having sent orders." If it stays DRAFT at evaluation, the empire counts as NMR (UC-024).
2. Use case ends.

### AF-4: Deadline passed

**Branches from:** Main Flow step 2, or AF-2 / AF-3
**Condition:** The deadline has passed or the turn is EVALUATING.

1. System rejects the action: "The deadline for turn (n) has passed. Orders can no longer be changed." The deadline is checked against the server time with every change.
2. The order sheet becomes read-only: the banner says "Locked" and whether the submitted orders count.
3. Use case ends.

### AF-5: Not a player of the game

**Branches from:** Main Flow step 1
**Condition:** User has no ACTIVE empire in the game.

1. System shows "not found", as for an unknown game, so nothing about the game is revealed (as UC-012 AF-2). This covers users without an empire, the game master, players who left and ended games.
2. Use case ends.

### AF-6: Database error

**Branches from:** Main Flow step 4 or AF-2 step 1
**Condition:** The change cannot be stored.

1. System shows "Failed to save orders. Please try again." The previous state of the sheet is kept.
2. Use case ends.

---

## Postconditions

- **On success:** The OrderSheet for the current turn is SUBMITTED with the latest orders; submitted_at holds the time of the last change.
- **On failure:** The OrderSheet keeps its previous status and content.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Orders can only be submitted, changed or withdrawn while the game is ACTIVE, the turn is OPEN and the deadline has not passed. |
| BR-02 | Blocking errors prevent submitting. Over-budget production is only a warning: it is cut during evaluation (UC-013 BR-05). |
| BR-03 | A submitted order sheet may be revised or withdrawn any number of times until the deadline. When evaluation starts, the sheet is locked and only the last saved version counts. |
| BR-04 | Each empire has exactly one OrderSheet per turn. |
| BR-05 | submitted_at is the server time of the last submission or change. |
| BR-06 | Only a SUBMITTED sheet counts as orders received. An empire whose sheet is missing or still DRAFT at evaluation counts as NMR (UC-024); its draft orders are not executed. |
| BR-07 | Express secret messages (UC-018 AF-2) are delivered when sent and cannot be recalled by revising the sheet. |

---

## Tests

- [x] Main Flow covered (steps 1–6)
- [x] AF-1 … AF-6 covered
- [x] BR-01 … BR-06 covered; for BR-06 the order sheet side (only SUBMITTED counts), the NMR count itself is tested with UC-021 / UC-024
- [ ] BR-07 is tested with UC-018 (express messages do not exist yet)

---

## UI Surface

- **Order sheet page (`/games/N/orders`):** heading "Orders for turn N", subtitle with game, ruler and player number.
- **Status banner:** "Draft" (submit by the deadline) / "Submitted at (time), changeable until (deadline)" with "Withdraw submission" / "Locked"; times in the browser's time zone.
- **Tabs:** "Summary" with one block per section (its orders, warnings and errors, and "Edit" to open the section), sections not built yet as one quiet line each, and "Submit orders" while not submitted; then one tab per built section (now "Votes", UC-019).
- **Read-only view** after the deadline or once the evaluation started.
- **Links:** "Orders for turn N" in the turn report bar; "Turn report", "Back to start" and "Log out" at the bottom.

| Page | Access |
|------|--------|
| Order sheet (`/games/N/orders`) | Logged-in user with an ACTIVE empire in the ACTIVE game; everyone else "not found" (AF-5) |
