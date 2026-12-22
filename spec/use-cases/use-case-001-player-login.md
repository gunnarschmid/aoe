# UC-001: Player Login

> User login and authentication flow.

---

**Goal:** As a player or game master, I want to log in with my credentials so that I can access the game application.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Unauthenticated user (player or game master)

---

## Preconditions

- User has a registered account with username and password.
- User is not already authenticated.

---

## Trigger

User navigates to the login page or is redirected there after attempting to access a protected resource.

---

## Main Flow

1. System displays the login form with username and password fields.
2. Actor enters their username and password.
3. Actor clicks the "Login" button.
4. System validates credentials against stored user records.
5. System authenticates the user and creates a session.
6. System redirects the user to the dashboard (player dashboard if role is PLAYER, admin dashboard if role is ADMIN).

---

## Alternative Flows

### AF-1: Invalid Credentials

**Branches from:** Main Flow step 4
**Condition:** Username does not exist or password is incorrect.

1. System displays an error message: "Invalid username or password."
2. Actor corrects their credentials and retries.
3. Returns to Main Flow step 3.

### AF-2: Account Locked or Disabled

**Branches from:** Main Flow step 4
**Condition:** User account exists but is disabled or locked.

1. System displays an error message: "Your account is not active. Contact the administrator."
2. Use case ends.

---

## Postconditions

- **On success:** User is authenticated; a session is established; user is redirected to their dashboard.
- **On failure:** No session is created; user remains on the login page; error message is displayed.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Username and password fields are both mandatory. |
| BR-02 | Passwords are hashed and never stored in plain text. |
| BR-03 | Sessions expire after a configurable idle timeout. |

---

## Tests

- [ ] Main Flow covered (steps 1–6)
- [ ] AF-1 (invalid credentials) covered
- [ ] AF-2 (account disabled) covered
- [ ] BR-01, BR-02, BR-03 covered

---

## UI Surface

- **Login Page:** Accessible to unauthenticated users. Contains username field, password field, "Login" button, and an error message area.

| Page | Access |
|------|--------|
| Login | Anonymous |
