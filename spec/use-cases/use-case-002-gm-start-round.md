# UC-002: Game Master Starts a Round

> Game master initiates a new game round.

---

**Goal:** As a game master, I want to start a new round so that players can join and begin playing.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Game Master (authenticated admin user)

---

## Preconditions

- User is authenticated and has the ADMIN role.
- User is on the admin dashboard or round management screen.

---

## Trigger

Game Master clicks the "Start New Round" or "Create Round" button.

---

## Main Flow

1. System displays a form to create and start a new round.
2. Actor enters the round name and other configuration details (e.g., round description).
3. Actor clicks "Create and Start Round."
4. System validates the input (name is not empty, etc.).
5. System creates a new Round with status ACTIVE, sets the admin_user_id to the current user, and records the started_at timestamp.
6. System displays a success message and shows the round details page.
7. System adds the game master as a participant (optional, depending on game rules).

---

## Alternative Flows

### AF-1: Validation Error

**Branches from:** Main Flow step 4
**Condition:** Round name is empty or other validation fails.

1. System displays an error message indicating which field is invalid.
2. Actor corrects the input and retries.
3. Returns to Main Flow step 3.

### AF-2: Database Error

**Branches from:** Main Flow step 5
**Condition:** System fails to persist the round to the database.

1. System displays an error message: "Failed to create round. Please try again."
2. Use case ends without creating a round.

---

## Postconditions

- **On success:** A new Round is created with status ACTIVE; admin_user_id is set; started_at timestamp is recorded; Game Master is redirected to the round details or player management screen.
- **On failure:** No Round is created; user remains on the form or dashboard.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Round name is mandatory and must be non-empty. |
| BR-02 | Only users with ADMIN role can start a round. |
| BR-03 | A round starts in ACTIVE status immediately upon creation. |
| BR-04 | Each round has exactly one admin (Game Master). |

---

## Tests

- [ ] Main Flow covered (steps 1–7)
- [ ] AF-1 (validation error) covered
- [ ] AF-2 (database error) covered
- [ ] BR-01, BR-02, BR-03, BR-04 covered

---

## UI Surface

- **Create Round Form:** Accessible only to authenticated admin users. Contains fields for round name, description (optional), and buttons to create or cancel.
- **Round Details Page:** Displays the newly created round with options to manage players, view game state, and end the round.

| Page | Access |
|------|--------|
| Create Round Form | Admin |
| Round Details | Admin |
