# UC-009: Player Logout

> User logs out of the application and ends their session.

---

**Goal:** As a player or game master, I want to log out so that my session is ended and my account is secure.

**Status:** Pending
**Date:** [YYYY-MM-DD]

---

## Actors

- **Primary actor:** Authenticated user (player or game master)

---

## Preconditions

- User is authenticated and has an active session.
- User is on any page within the application.

---

## Trigger

User clicks the "Logout" button (typically in the navigation bar or user menu).

---

## Main Flow

1. System displays a confirmation dialog or immediately proceeds to logout.
2. Actor confirms logout (if confirmation is shown).
3. System invalidates the user's session and authentication token.
4. System clears all session data.
5. System redirects the user to the login page.
6. System displays a message: "You have been logged out successfully."

---

## Alternative Flows

### AF-1: User Cancels Logout

**Branches from:** Main Flow step 2
**Condition:** Confirmation dialog is shown and user clicks "Cancel."

1. System dismisses the dialog.
2. User remains logged in.
3. Use case ends.

### AF-2: Session Already Expired

**Branches from:** Main Flow step 3
**Condition:** Session has already expired due to timeout.

1. System detects that the session is no longer valid.
2. System proceeds with cleanup and redirects to login page.
3. User is informed that their session expired.

---

## Postconditions

- **On success:** User session is invalidated; user is redirected to login page; authentication token is cleared.
- **On failure:** User remains authenticated and can retry logout.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Logout invalidates all authentication tokens and session data for the user. |
| BR-02 | After logout, user must re-authenticate to access the application. |
| BR-03 | Logout can be triggered from any authenticated page. |
| BR-04 | Session timeout triggers automatic logout after a configurable period of inactivity. |

---

## Tests

- [ ] Main Flow covered (steps 1–6)
- [ ] AF-1 (user cancels) covered
- [ ] AF-2 (session already expired) covered
- [ ] BR-01, BR-02, BR-03, BR-04 covered

---

## UI Surface

- **Logout Button:** Available in the navigation bar or user menu on all authenticated pages.
- **Confirmation Dialog (Optional):** Requests confirmation before logging out.
- **Login Page:** Displayed after successful logout.

| Page | Access |
|------|--------|
| All Authenticated Pages | Authenticated Player or Admin |
