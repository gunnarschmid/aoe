# UC-031: Admin Creates a Game

---

**Goal:** As the admin, I want to create a new game and assign a user as its game master so that the game master can fill and start it (UC-011).

**Status:** Implemented
**Date:** 2026-12-22

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Admin
- **Secondary actors:** The assigned game master (notified by email); SMTP mail server

---

## Preconditions

- The admin is logged in (UC-001).

---

## Trigger

The admin clicks "Create game" on the Games page (`/admin/games`), which the start page links to next to "Settings".

---

## Main Flow

1. Admin clicks "Create game".
2. System opens a dialog with the field "Name" (optional) and the field "Game master", a list of all users who can be game master (BR-02), each shown with username and email.
3. Admin enters a name or leaves it empty, and picks a game master.
4. Admin clicks "Create".
5. System creates the Game with the next game_number (BR-04), status SETUP, the trimmed name or "Game N" if it is empty (BR-05), and the chosen user as game master (Game.game_master_user_id).
6. System sends the game master the email "You are game master of game N: <name>", which links to the game's administration page `/games/N/admin` (BR-06).
7. System closes the dialog, shows the new game in the list of games and shows the notification "Game N created".

---

## Alternative Flows

### AF-1: No eligible user

**Branches from:** Main Flow step 2
**Condition:** No user can be game master (BR-02).

1. System shows in the dialog: "No user can be game master yet. A game master needs an active account with a confirmed email address."
2. System disables "Create".
3. Use case ends when the admin closes the dialog.

### AF-2: Name too long

**Branches from:** Main Flow step 4
**Condition:** The name has more than 40 characters after trimming.

1. System shows the error "At most 40 characters" at the field "Name".
2. Returns to Main Flow step 3.

### AF-3: User no longer eligible

**Branches from:** Main Flow step 5
**Condition:** The chosen user can no longer be game master, for example because the account was disabled or deleted after the dialog opened.

1. System creates no game and shows the error "This user can no longer be game master. Choose another one." at the field "Game master".
2. System refreshes the list of users who can be game master.
3. Returns to Main Flow step 3.

### AF-4: Email cannot be sent

**Branches from:** Main Flow step 6
**Condition:** The mail server does not accept the email.

1. System keeps the game; it is created as in step 5.
2. System logs the failure as a warning.
3. System closes the dialog, shows the new game in the list and shows the notification "Game N created. The email to the game master could not be sent."
4. Use case ends.

### AF-5: Admin cancels

**Branches from:** Main Flow steps 2–4
**Condition:** The admin clicks "Cancel" or closes the dialog.

1. System closes the dialog without creating a game.
2. Use case ends.

---

## Postconditions

- **On success:** A Game exists with the next game number, status SETUP, its name (or "Game N") and its game master, still without Empires or Turns. The game master has been sent the email, or the failure to send it is logged (AF-4). The game master can now fill and start it (UC-011).
- **On failure:** No Game is created and no game number is used up (AF-1, AF-3 before retrying, AF-5).

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only the admin can open the Games page and create games. |
| BR-02 | A game master can be any user with role USER whose account is enabled, has a confirmed email address and is not anonymized. This includes users who play in other games or are on a waiting list (UC-010); UC-011 BR-07 keeps them out of the seats of their own game. |
| BR-03 | A user can be game master of several games at the same time. |
| BR-04 | Game numbers are unique and sequential, start at 1 and are never reused; a game that could not be created uses up no number. |
| BR-05 | The name is optional and trimmed, has at most 40 characters and need not be unique. An empty name is stored as "Game N", where N is the game number. |
| BR-06 | The email names the game number and name and links to the game's administration page. It contains no other data; the page requires login. |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 1–7)
- [x] AF-1, AF-2, AF-3, AF-4, AF-5 covered
- [x] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06 covered

---

## UI Surface

- **Games page (`/admin/games`):** list of all games with game number, name, status and game master, newest first; button "Create game". Reached from the start page through a "Games" button next to "Settings", shown to the admin only.
- **Create-game dialog:** text field "Name" (optional, at most 40 characters; shows the default name, e.g. "Game 3", as placeholder), a selection "Game master" (username and email of each eligible user), buttons "Create" and "Cancel".
- **Email to the game master:** subject "You are game master of game N: <name>", with the link to `/games/N/admin`.

| Page | Access |
|------|--------|
| Games (`/admin/games`), with the create-game dialog | Admin |
| Start page (`/`), button "Games" | Shown to the admin only |
| Game administration (`/games/N/admin`, specified in UC-011) | Game master of the game; the admin read-only |
