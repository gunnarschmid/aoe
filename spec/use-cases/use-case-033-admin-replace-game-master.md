# UC-033: Admin Replaces the Game Master of a Game

> The admin hands a game to another game master, for example before disabling or deleting the current one (UC-032 AF-6). The data model gives the admin this right: "the new game master takes over all of the game master's rights in that game at once."

---

**Goal:** As the admin, I want to replace the game master of a game so that a game goes on when its game master can no longer run it.

**Status:** Implemented
**Date:** 2026-12-24

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Admin
- **Secondary actors:** Mail server (emails to the old and the new game master)

---

## Preconditions

- The user is logged in as the admin.
- The game is in set-up or running (not ended).

---

## Trigger

The admin clicks "Replace game master" on the game's administration page, or follows the link of UC-032 AF-6.

---

## Main Flow

1. System opens a dialog with the current game master and the field "New game master": a list of the users who can take over (BR-02), each with username and email.
2. Admin picks the new game master and clicks "Replace".
3. System makes the chosen user the game master of the game (BR-03).
4. System emails the new game master "You are game master of game N: <name>", with a link to the game's administration page, as in UC-031 BR-06.
5. System emails the old game master that they no longer run game N, unless their account is anonymized (BR-05).
6. System logs the change, closes the dialog, shows the new game master on the game page and shows the notification "<username> is now game master of game N."

---

## Alternative Flows

### AF-1: No user can take over

**Branches from:** Main Flow step 1
**Condition:** No user can take over (BR-02).

1. System shows "No user can take over this game. A game master needs an active account with a confirmed email address and no seat in this game." and disables "Replace".
2. Use case ends when the admin closes the dialog.

### AF-2: User no longer eligible

**Branches from:** Main Flow step 3
**Condition:** The chosen user can no longer take over, for example because their account was disabled or they got a seat in this game after the dialog opened.

1. System changes nothing and shows "This user can no longer take over. Choose another one." at the field.
2. System refreshes the list.
3. Returns to Main Flow step 2.

### AF-3: Game ended meanwhile

**Branches from:** Main Flow step 3
**Condition:** The game ended after the dialog opened.

1. System changes nothing and shows "This game has ended."
2. Use case ends.

### AF-4: Email cannot be sent

**Branches from:** Main Flow steps 4–5
**Condition:** The mail server does not accept an email.

1. System keeps the change and logs the failure as a warning.
2. System adds " An email could not be sent." to the notification.
3. Use case continues.

### AF-5: Admin cancels

**Branches from:** Main Flow steps 1–2
**Condition:** Admin clicks "Cancel" or closes the dialog.

1. System closes the dialog without a change.
2. Use case ends.

### AF-6: Database error

**Branches from:** Main Flow step 3
**Condition:** The change cannot be stored.

1. System shows "Failed to save. Please try again." and sends no email.
2. Use case ends; the game keeps its game master.

---

## Postconditions

- **On success:** The game has the new game master, who has all of the game master's rights in it at once; the old one has none in this game. Both have been emailed (or the failure is logged).
- **On failure:** The game keeps its game master; no email is sent.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only the admin replaces a game master, and only for a game in set-up or running. |
| BR-02 | The new game master is a user who can be game master (UC-031 BR-02: role USER, enabled, email confirmed, not anonymized), is not the current one and holds no seat in this game (one part per game). A user on the waiting list or in other games can take over; UC-011 BR-07 then keeps them out of this game's seats. |
| BR-03 | The change applies at once, also while a turn is being evaluated: every game master page of this game is open to the new game master and closed to the old one from the next request on. Nothing else in the game changes: deadlines, the Galactic Media under review, neutral strategy and seat offers stay as they are. |
| BR-04 | Players are not told; the game master is not part of their reports. |
| BR-05 | The email to the old game master names the game and says that the admin handed it to someone else; it does not name the new game master. |
| BR-06 | Every change is logged with the admin, the game, the old and the new game master and the time. |

---

## Tests

- [x] Main Flow covered (steps 1–6)
- [x] AF-1 … AF-6 covered
- [x] BR-01 … BR-06 covered

---

## UI Surface

- **Game administration page:** for the admin, a "Replace game master" button next to the game master's name while the game is in set-up or running. The rest of the page stays read-only for the admin (UC-011 BR-09).
- **Dialog:** the current game master, the list of users who can take over, "Replace" and "Cancel".

| Page | Access |
|------|--------|
| Game administration (replace dialog) | Admin |

---

## Implementation Decisions

- The game master's rights were already checked against the game's current game master on every request, so nothing else had to change for BR-03.
- Main Flow step 5's exception for an anonymized old game master cannot occur: UC-032 AF-6 refuses to delete the game master of a game that has not ended.
- The dialog lists the candidates as the create-game dialog does (UC-031), as "username (email)".
