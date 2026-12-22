# UC-003: Game Master Ends a Round

> Game master concludes an active game round.

---

**Goal:** As a game master, I want to end a round so that it transitions to a finished state and no more turns can be submitted.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Game Master (authenticated admin user)

---

## Preconditions

- User is authenticated and has the ADMIN role.
- User is viewing a round that has status ACTIVE.
- User is the admin who started the round.

---

## Trigger

Game Master clicks the "End Round" button on the round details page.

---

## Main Flow

1. System displays a confirmation dialog: "Are you sure you want to end this round? Players will no longer be able to submit turns."
2. Actor confirms the action by clicking "End Round."
3. System updates the Round's status to ENDED and records the ended_at timestamp.
4. System displays a success message.
5. System redirects the Game Master to the round history or admin dashboard.

---

## Alternative Flows

### AF-1: User Cancels the Action

**Branches from:** Main Flow step 2
**Condition:** Actor clicks "Cancel" on the confirmation dialog.

1. System dismisses the dialog.
2. Use case ends without modifying the round.

### AF-2: Round Already Ended

**Branches from:** Main Flow step 1
**Condition:** Round status is already ENDED.

1. System displays an error message: "This round has already been ended."
2. Use case ends.

### AF-3: Permission Denied

**Branches from:** Main Flow step 1
**Condition:** Authenticated user is not the admin of this round.

1. System displays an error message: "You do not have permission to end this round."
2. Use case ends.

### AF-4: Database Error

**Branches from:** Main Flow step 3
**Condition:** System fails to persist the status change.

1. System displays an error message: "Failed to end round. Please try again."
2. Use case ends without modifying the round.

---

## Postconditions

- **On success:** Round status transitions to ENDED; ended_at timestamp is recorded; players can no longer submit new turns.
- **On failure:** Round status remains ACTIVE; user remains on the round details page or is notified of the error.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only the round's admin (Game Master) can end the round. |
| BR-02 | A round can only be ended if its status is ACTIVE. |
| BR-03 | Ending a round prevents further turn submissions by players. |
| BR-04 | The ended_at timestamp is recorded when a round is ended. |

---

## Tests

- [ ] Main Flow covered (steps 1–5)
- [ ] AF-1 (user cancels) covered
- [ ] AF-2 (round already ended) covered
- [ ] AF-3 (permission denied) covered
- [ ] AF-4 (database error) covered
- [ ] BR-01, BR-02, BR-03, BR-04 covered

---

## UI Surface

- **Round Details Page:** Shows the round details with an "End Round" button visible only if the user is the admin and the round is ACTIVE.
- **Confirmation Dialog:** Modal dialog requesting confirmation before ending the round.

| Page | Access |
|------|--------|
| Round Details | Admin (round admin only) |
