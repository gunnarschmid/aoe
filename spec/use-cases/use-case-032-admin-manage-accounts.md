# UC-032: Admin Manages Accounts

> The admin finds any account and disables, re-enables, confirms or deletes it. Game history is never lost: an account that took part in a game is anonymized, not deleted (data model, Roles and Game Membership).

---

**Goal:** As the admin, I want to find any account and disable, re-enable, confirm or delete it so that I can stop misuse, help users who are stuck and let people leave for good without losing any game's history.

**Status:** Implemented
**Date:** 2026-12-24

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Admin
- **Secondary actors:** Mail server (emails to the account's user)

---

## Preconditions

- The user is logged in as the admin (UC-001, UC-029).

---

## Trigger

The admin clicks "Accounts" on the start page.

---

## Main Flow

1. System shows the accounts page with every account except the admin's own (BR-01). Each row shows username, email, status (Active, Awaiting confirmation, Disabled or Anonymized, BR-02), created date and its parts: the games it plays in and the games it runs as game master.
2. Admin searches by username or email, or filters by status.
3. System shows only the matching accounts.
4. Admin opens an account.
5. System shows the account's details: its seats (game, player number, empire status), the games it runs as game master with their status, its waiting list entries and its Hall of Fame entries, plus the actions its status allows (BR-03).
6. Admin clicks "Disable", optionally enters a message to the user, and confirms.
7. System disables the account (BR-04) and ends all of its sessions at once: any page the user has open returns to the login page (BR-05).
8. System emails the user that their account has been disabled, with the admin's message if one was entered (BR-06).
9. System logs the change (BR-09), shows the account as Disabled and shows the notification "Account <username> disabled."

---

## Alternative Flows

### AF-1: Re-enable a disabled account

**Branches from:** Main Flow step 6
**Condition:** The account is Disabled.

1. Admin clicks "Enable" and confirms.
2. System enables the account. It regains exactly the parts it had: its seats and the games it runs are unchanged (data model, Re-enabling).
3. System emails the user that their account is active again, with a link to the login page (BR-06).
4. System logs the change, shows the account as Active and shows the notification "Account <username> enabled."
5. Use case ends.

### AF-2: Confirm an email by hand

**Branches from:** Main Flow step 6
**Condition:** The account is Awaiting confirmation.

1. Admin clicks "Confirm email" and confirms.
2. System sets the email as confirmed, enables the account and invalidates its open confirmation links, as if the user had used the link (UC-028).
3. System emails the user that their address has been confirmed and that they can log in, with a link to the login page (BR-06).
4. System logs the change, shows the account as Active and shows the notification "Email of <username> confirmed."
5. Use case ends.

### AF-3: Resend the confirmation link

**Branches from:** Main Flow step 6
**Condition:** The account is Awaiting confirmation.

1. Admin clicks "Send confirmation link again".
2. System sends a new confirmation link as in UC-028 and shows the notification "Confirmation link sent to <email>."
3. Use case ends.

### AF-4: Delete an account

**Branches from:** Main Flow step 6
**Condition:** Admin clicks "Delete". The account is not Anonymized.

1. System shows what will happen (BR-07): "deleted completely" for an account that never took part in a game, otherwise "anonymized: the games keep its empires and show it as former player". It asks the admin to type the username, and offers an optional message to the user.
2. Admin types the username and confirms.
3. System sends the user the email that their account has been deleted, to the address it had, with the admin's message if one was entered (BR-06).
4. System deletes or anonymizes the account (BR-07) and ends all of its sessions at once (BR-05).
5. System logs the change and shows the notification "Account <username> deleted." or "Account <username> anonymized."
6. For a deleted account, System returns to the account list; an anonymized one stays shown, read-only (AF-7).
7. Use case ends.

### AF-5: Username typed wrong

**Branches from:** AF-4 step 2
**Condition:** The typed text is not the account's username.

1. System keeps "Delete" disabled until the text matches.
2. Returns to AF-4 step 2.

### AF-6: Game master of a game that has not ended

**Branches from:** Main Flow step 6, AF-4 step 1
**Condition:** The account is the game master of a game in set-up or running.

1. System refuses: "<username> runs game N. Assign a new game master first." with a link to that game (UC-033).
2. Use case ends; the account is unchanged.

### AF-7: Anonymized account

**Branches from:** Main Flow step 5
**Condition:** The account is Anonymized.

1. System shows the account read-only, with its placeholder name and its parts, and offers no action (BR-07).
2. Use case ends.

### AF-8: No matching account

**Branches from:** Main Flow step 3
**Condition:** No account matches the search or filter.

1. System shows "No account matches."
2. Returns to Main Flow step 2.

### AF-9: Account changed meanwhile

**Branches from:** Main Flow step 7, AF-1 step 2, AF-2 step 2, AF-4 step 4
**Condition:** The account's status changed since the page was shown, for example because the user confirmed their email.

1. System changes nothing and shows "This account has changed. Check it again."
2. System shows the account as it is now.
3. Returns to Main Flow step 5.

### AF-10: Email cannot be sent

**Branches from:** Main Flow step 8, AF-1 step 3, AF-2 step 3, AF-4 step 3
**Condition:** The mail server does not accept the email.

1. System keeps the change.
2. System logs the failure as a warning and adds " The email to the user could not be sent." to the notification.
3. Use case continues.

### AF-11: Database error

**Branches from:** Main Flow step 7, AF-1 step 2, AF-2 step 2, AF-4 step 4
**Condition:** The change cannot be stored.

1. System shows "Failed to save. Please try again." and sends no email.
2. Use case ends; the account is unchanged.

---

## Postconditions

- **On success:** The account has the new status; a disabled or deleted user is logged out everywhere; the user has been emailed (or the failure is logged); the change is logged. Every game keeps its empires, reports, orders, Galactic Media and Hall of Fame entries.
- **On failure:** The account and its sessions are unchanged and no email is sent.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Only the admin opens the accounts page. The admin's own account is not listed and cannot be changed here. |
| BR-02 | Status: Anonymized when `anonymized_at` is set; Awaiting confirmation when the account is not enabled and its email is not confirmed; Disabled when it is not enabled and its email is confirmed; else Active (UC-001 BR-06). |
| BR-03 | Actions by status: Active — Disable, Delete. Disabled — Enable, Delete. Awaiting confirmation — Confirm email, Send confirmation link again, Delete. Anonymized — none. |
| BR-04 | Disabling changes nothing else (data model, Disabling). The account keeps its seats, the games it runs and its waiting list places. Its empires count as "no moves received" until the game master hands them on (UC-024 BR-07). Game set-up (UC-011) and stand-by offers (UC-024) skip disabled accounts; they keep their place on the waiting list. A seat already offered to the account passes on at once (UC-024 AF-6). |
| BR-05 | Disabling, deleting and anonymizing end all of the user's sessions at once; the next request of any open page goes to the login page. |
| BR-06 | Every change emails the user: disabled, enabled again, email confirmed, deleted. The email names what changed and, where entered, the admin's message; it contains no other account data. The deletion email goes out before the address is removed. |
| BR-07 | Deleting follows the data model: an account that never took part in a game (no Empire, never game master, no Hall of Fame entry) is deleted completely, with its waiting list entries and confirmation and reset links. Any other account is anonymized: `anonymized_at` is set, it is disabled, username and email become placeholders derived from its id, the password is removed, and its waiting list entries and links are deleted. Wherever a username was shown, the pages show "former player". An anonymized account can never log in again or be enabled. |
| BR-08 | Once an account is anonymized or deleted, its email address and username are free for a new account (UC-028). |
| BR-09 | Every change is logged with the admin, the account, the action and the time. |
| BR-10 | The admin's message has at most 500 characters. |

---

## Tests

- [x] Main Flow covered (steps 1–9)
- [x] AF-1 … AF-11 covered
- [x] BR-01 … BR-10 covered

---

## UI Surface

- **Start page:** an "Accounts" button for the admin, next to "Games" and "Settings".
- **Accounts page:** a search field, a status filter and a table of the accounts (username, email, status, created, parts). A row opens the account.
- **Account details:** the account's facts and parts, with the actions its status allows (BR-03). Each action asks for confirmation; "Delete" also asks for the username.

| Page | Access |
|------|--------|
| Accounts | Admin |
| Account details | Admin |

---

## Prerequisites Outside This Use Case

- **Data model and migration (V1):** the column `app_user.anonymized_at`, which the data model already describes.
- **Sessions:** a record of each user's sessions, so that they can be ended at once (BR-05).
- **"Former player":** every page that shows a username today shows "former player" for an anonymized account: the GM's empires table and empire page (UC-007), the seats grid (UC-011, UC-024), the Hall of Fame and final standings (UC-023).
- **Game master replacement:** AF-6 points to UC-033.

---

## Implementation Decisions

- **Routes:** the accounts page is `/admin/accounts`, one account `/admin/accounts/{id}`. The admin's own id gives "not found" (BR-01).
- **Placeholders (BR-07):** an anonymized account is named "former player <id>" and gets the address `former-player-<id>@anonymized.invalid`. The space in the name is not allowed at registration, so the placeholder can never collide with a new account (BR-08). `password_hash` is null; login treats the account like an unknown username.
- **Sessions (BR-05):** the existing session register of UC-030 ends them.
- **Deletion email (BR-06, AF-11):** the address is captured before the change and the email goes out after it is stored, so a change that fails sends nothing.
- **"Took part" (BR-07):** an account took part when any empire, game, Hall of Fame entry or seat departure refers to it. A game master that UC-033 replaced and who never played counts as never having taken part, since no game refers to them any more.
- **Waiting list (BR-07):** a seat offered to a deleted stand-by player goes to the next stand-by player, as when a player leaves the list (UC-024).
- **Resend (AF-3):** UC-028's limits apply; a refused resend says "A link was sent less than a minute ago, or too often today. Try again later."
- **Several anonymized accounts** all show as "former player" in the list; their details pages tell them apart by their games.
