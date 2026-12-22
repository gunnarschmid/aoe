# UC-001: Player Login

**Goal:** As a player or game master, I want to log in with my credentials so that I can access the game application.

**Status:** Implemented
**Date:** 2026-12-22

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Visitor who has an account (player or game master) and is not logged in

---

## Preconditions

- The visitor's account exists: created by sign-up (UC-028) or as the initial admin (UC-029).
- The visitor is not logged in.

---

## Trigger

The visitor opens the login page (`/login`): directly, with "Log in" on the start page, with "Go to login" after confirming an email (UC-028) or resetting a password (UC-030), or by being redirected there after opening a page that requires login.

---

## Main Flow

1. System shows the login page with the fields "Username" and "Password", the button "Log in", the link "Forgot password?" and, while registration is open, "New here? Create account".
2. Visitor enters their username and password.
3. Visitor clicks "Log in".
4. System checks the credentials (BR-01, BR-04, BR-05).
5. System creates an authenticated session with a new session id (BR-08).
6. System shows the page the visitor originally requested, otherwise the start page (`/`). The start page becomes the player dashboard in UC-005; for an admin it offers the admin pages, such as the settings of UC-028 AF-10.

---

## Alternative Flows

### AF-1: Invalid credentials

**Branches from:** Main Flow step 4
**Condition:** The username is unknown, or the password is wrong, including for a disabled account (BR-05).

1. System shows the error "Incorrect username or password" with the text "Check that you have entered the correct username and password and try again."
2. Returns to Main Flow step 2.

### AF-2: Email not confirmed

**Branches from:** Main Flow step 4
**Condition:** The password is correct, but the account's email has not been confirmed yet (UC-028 BR-06).

1. System shows the error "Email not confirmed" with the text "Confirm your email address with the link we sent you, then log in." and a button "Send a new confirmation link".
2. Visitor clicks "Send a new confirmation link".
3. System sends a new confirmation link, subject to the rate limit of UC-028 BR-09, and shows "We have sent a new link. Please check your inbox.", "Please wait before requesting another email." or "We could not send the email. Please try again later."
4. Use case ends; the visitor continues with UC-028 Main Flow step 8.

### AF-3: Account disabled

**Branches from:** Main Flow step 4
**Condition:** The password is correct, the email is confirmed, but the admin has disabled the account.

1. System shows the error "Account not active" with the text "Your account is not active. Contact the administrator."
2. Use case ends.

### AF-4: Forgot password

**Branches from:** Main Flow step 2
**Condition:** The visitor does not know their password.

1. Visitor clicks "Forgot password?".
2. Continues with UC-030.

### AF-5: No account yet

**Branches from:** Main Flow step 1
**Condition:** The visitor has no account and registration is open.

1. Visitor clicks "Create account".
2. Continues with UC-028.

### AF-6: Already logged in

**Branches from:** Main Flow step 1
**Condition:** The visitor is already logged in.

1. System forwards to the start page (`/`) instead of showing the login form.
2. Use case ends.

---

## Postconditions

- **On success:** The visitor is logged in with the role of their account; the session has a new id; the requested page or the start page is shown.
- **On failure:** No session is logged in; the visitor stays on the login page with an error message. A failed login changes nothing in the account.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Username and password are both mandatory. |
| BR-02 | Passwords are stored only as BCrypt hashes (with an algorithm prefix, so the algorithm can be changed later) and are never logged or shown. |
| BR-03 | A session stays alive as long as a browser tab of the application is open. After the last tab is closed, the session ends after an idle timeout of 30 minutes; the timeout is configurable. Logging out (UC-009) or a password reset (UC-030 BR-07) ends it at once. |
| BR-04 | The username is compared regardless of case. The session carries the spelling stored with the account. |
| BR-05 | The login page reveals the state of an account only after the correct password: an unknown username and a wrong password get the same message (AF-1), also for disabled and unconfirmed accounts. |
| BR-06 | Only enabled accounts can log in. Whether a disabled account awaits email confirmation (AF-2) or was disabled by the admin (AF-3) is decided by the account's email confirmation (UC-028 BR-06, UC-030 BR-06). |
| BR-07 | The account's role becomes its account-wide access: USER (still stored as PLAYER until the role rename, see the data model) or ADMIN. Admin pages require ADMIN. Being game master or player is not a role: it is decided per game (data model, "Roles and Game Membership"). |
| BR-08 | The session id changes at login (protection against session fixation). |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 1–6)
- [x] AF-1, AF-2, AF-3, AF-4, AF-5, AF-6 covered
- [x] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06, BR-07, BR-08 covered

---

## UI Surface

- **Login page:** the application name, the heading "Log in", the fields "Username" and "Password", the button "Log in", the link "Forgot password?" (UC-030), and below the form "New here? Create account" while registration is open (UC-028). Error messages appear in the form above the fields; for an unconfirmed account a button "Send a new confirmation link" and its status text appear below the form.
- **Layout:** the same public page layout as the start page and the pages of UC-028 and UC-030.

| Page | Access |
|------|--------|
| Login (`/login`) | Anonymous |
