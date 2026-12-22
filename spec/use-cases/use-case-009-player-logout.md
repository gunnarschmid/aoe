# UC-009: Player Logout

**Goal:** As a player or game master, I want to log out so that my session is ended and my account is secure.

**Status:** Implemented
**Date:** 2026-12-22

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Logged-in user (player or game master)

---

## Preconditions

- The user is logged in (UC-001).

---

## Trigger

The user clicks "Log out" on any page shown to logged-in users (BR-03).

---

## Main Flow

1. User clicks "Log out".
2. System ends the user's session in this browser (BR-01).
3. System shows the login page (UC-001) with the note "You have been logged out." above the login form.

---

## Alternative Flows

### AF-1: Session already ended

**Branches from:** Main Flow step 1
**Condition:** The session ended before the click: it expired (UC-001 BR-03), was ended by a password reset (UC-030 BR-07), or the user logged out in another tab of the same browser.

1. System reloads the page as for a visitor: a page that requires login leads to the login page, without the note of Main Flow step 3; a public page, such as the start page, is shown as for a visitor.
2. Use case ends.

---

## Postconditions

- **On success:** The session of this browser is ended; no page that requires login can be opened without logging in again; the login page shows the note "You have been logged out."
- **On failure:** If the session had already ended (AF-1), the user is not logged in either; nothing else changes.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Logging out ends the whole session of this browser: all its tabs are logged out. Sessions in other browsers or on other devices stay logged in; a password reset ends those (UC-030 BR-07). |
| BR-02 | After logging out, every page that requires login leads to the login page, also when the user goes back in the browser history. |
| BR-03 | "Log out" is available on every page shown to a logged-in user. |
| BR-04 | Logging out takes one click and asks for no confirmation. |
| BR-05 | A logout can be started only from the application itself: a link or form on another website cannot log the user out. |
| BR-06 | The note "You have been logged out." appears only right after a logout, not when the login page is opened in other ways, and not after a session expired (AF-1). |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 1–3)
- [x] AF-1 covered
- [x] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06 covered

---

## UI Surface

- **"Log out" button:** on every page shown to logged-in users. Today these are the start page, the admin settings page and the admin's Games page (UC-031); later pages, such as the dashboard of UC-005, get it as well.
- **Login page (UC-001):** after a logout, a short note "You have been logged out." above the login form.

| Page | Access |
|------|--------|
| Start page (`/`) | Anonymous; shows "Log out" to logged-in users |
| Admin settings (`/admin/settings`) | Admin |
| Games (`/admin/games`, UC-031) | Admin |
| Login (`/login`) | Anonymous |
