# UC-007: Game Master Views All Player Data in a Round

> Game master views aggregated data from all players in a round.

---

**Goal:** As a game master, I want to see all player data and turn submissions in a round so that I can monitor progress, evaluate the game state, and prepare for the next phase.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Game Master (authenticated admin user)

---

## Preconditions

- User is authenticated and has the ADMIN role.
- User is the admin who created the round.
- Round exists and has at least one player participant.

---

## Trigger

Game Master navigates to the round management page and clicks "View All Player Data" or similar.

---

## Main Flow

1. System queries the database for all PlayerRoundState records in the round.
2. System retrieves the most recent TurnData for each player.
3. System displays a summary view listing all players in the round with their current turn number and last submission time.
4. Actor clicks on a specific player to view their detailed game data and turn history.
5. System retrieves and displays all TurnData records for that player in that round.
6. System shows a detailed view of the player's current state and historical turns.

---

## Alternative Flows

### AF-1: No Players in Round

**Branches from:** Main Flow step 1
**Condition:** No PlayerRoundState records exist for the round.

1. System displays an empty state message: "No players have joined this round yet."
2. Use case ends.

### AF-2: Permission Denied

**Branches from:** Main Flow step 1
**Condition:** Authenticated user is not the admin of this round.

1. System displays an error message: "You do not have permission to view this round's data."
2. Use case ends.

### AF-3: Round Not Found

**Branches from:** Main Flow step 1
**Condition:** Round ID is invalid or the round no longer exists.

1. System displays an error message: "Round not found."
2. Use case ends.

---

## Postconditions

- **On success:** Game Master sees a summary of all players and their current progress; can click through to view detailed turn history for each player.
- **On failure:** Game Master is shown an error message or empty state.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only the round's admin can view all player data for that round. |
| BR-02 | Aggregated view shows current turn number and last submission time for each player. |
| BR-03 | Detailed player data shows all submitted turns in chronological order. |
| BR-04 | Game Master can view data for both ACTIVE and ENDED rounds. |

---

## Tests

- [ ] Main Flow covered (steps 1–6)
- [ ] AF-1 (no players in round) covered
- [ ] AF-2 (permission denied) covered
- [ ] AF-3 (round not found) covered
- [ ] BR-01, BR-02, BR-03, BR-04 covered

---

## UI Surface

- **Round Management Page:** Shows a summary table of all players in the round (name, current turn, last submission). Each player row is clickable.
- **Player Detail View:** Displays the full turn history for a selected player, including all submitted TurnData with timestamps and game state information.

| Page | Access |
|------|--------|
| Round Management | Admin (round admin only) |
| Player Detail View | Admin (round admin only) |
