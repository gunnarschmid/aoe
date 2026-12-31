# UC-028: Visitor Registers a Player Account

**Goal:** As a visitor, I want to create an account myself so that I can log in and sign up for games.

**Status:** Implemented
**Date:** 2026-12-22

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Visitor (not logged in)
- **Secondary actors:** Mail server (SMTP) that delivers the confirmation and warning emails; Admin, who switches registration on and off (AF-10)

---

## Preconditions

- The visitor is not logged in.
- The admin setting "registration open" is on.

---

## Trigger

The visitor clicks "Create account" on the login page (`/login`) or the sign-up button on the landing page (`/`), or opens `/register` directly.

---

## Main Flow

1. Visitor clicks "Create account".
2. System shows the sign-up form with the fields username, email, password and repeat password.
3. Visitor fills in the form and clicks "Create account".
4. System validates the input (BR-01 … BR-04).
5. System creates an AppUser with role USER, `enabled = false`, the normalized email and the BCrypt hash of the password.
6. System creates a one-time confirmation link valid for 24 hours and sends it by email to the given address.
7. System shows the page "Check your inbox", naming the email address and offering "Send again".
8. Visitor clicks the link in the email.
9. System checks the link, sets the account to `enabled = true` and invalidates the link.
10. System shows "Account confirmed" with a button to the login page (UC-001).

---

## Alternative Flows

### AF-1: Registration closed

**Branches from:** Main Flow step 1
**Condition:** The setting "registration open" is off.

1. System shows "Registration is currently closed." instead of the form. The "Create account" link and the landing-page button are hidden.
2. Use case ends.

### AF-2: Already logged in

**Branches from:** Main Flow step 1
**Condition:** The visitor is logged in.

1. System redirects to the player dashboard (UC-005).
2. Use case ends.

### AF-3: Invalid input

**Branches from:** Main Flow step 4
**Condition:** A field is empty, the username or email is malformed, the password is shorter than 10 characters, or the two passwords differ.

1. System shows an error message at each invalid field. The password fields are cleared; the other fields keep their values.
2. Returns to Main Flow step 3.

### AF-4: Username already taken

**Branches from:** Main Flow step 4
**Condition:** An account with the same username exists (compared regardless of case), confirmed or not.

1. System shows "This username is already taken." at the username field.
2. Returns to Main Flow step 3.

### AF-5: Email already in use

**Branches from:** Main Flow step 4
**Condition:** An account with the same email exists (compared regardless of case).

1. System does not create an account.
2. System sends the owner of the existing account an email, unless it already sent one within the last 24 hours (BR-12): "Someone tried to create an Ashes of Empire account with your email address. If this was you, log in or reset your password. Otherwise you can ignore this email." The email links to the login page and to the password reset (UC-030).
3. System shows the same "Check your inbox" page as in Main Flow step 7, so the visitor cannot tell whether the address is registered.
4. Use case ends.

### AF-6: Email cannot be sent

**Branches from:** Main Flow step 6
**Condition:** The mail server rejects the message or cannot be reached.

1. System keeps the disabled account and the link, and logs the error for the admin.
2. System shows "We could not send the confirmation email. Please try again later." with a "Send again" button.
3. Continues with AF-7 when the visitor clicks "Send again".

### AF-7: Send again

**Branches from:** Main Flow step 7 (or AF-6, AF-8)
**Condition:** Visitor clicks "Send again".

1. System checks the rate limit (BR-09).
2. System invalidates the previous link, creates a new one valid for 24 hours and sends it.
3. System shows "We have sent a new link." and returns to Main Flow step 8.
4. If the rate limit is reached, System shows "Please wait before requesting another email." and sends nothing.

### AF-8: Link expired

**Branches from:** Main Flow step 9
**Condition:** The link is older than 24 hours.

1. System shows "This link has expired." with a "Send a new link" button.
2. Continues with AF-7.

### AF-9: Link invalid or already used

**Branches from:** Main Flow step 9
**Condition:** The link is unknown, has been replaced by a newer one, or has already been used.

1. If it belongs to an account that is already confirmed, System shows "Your account is already confirmed." with a button to the login page.
2. Otherwise System shows "This link is not valid." with a link to the sign-up page.
3. Use case ends.

### AF-10: Admin switches registration on or off

**Branches from:** Precondition "registration open"
**Condition:** An admin opens the admin settings page.

1. System shows the current state of "registration open" as a toggle.
2. Admin switches it.
3. System stores the new value at once, without a separate save step, and confirms it in a notification; it applies immediately to the sign-up page, the login-page link and the landing-page button.
4. Use case ends.

---

## Postconditions

- **On success:** An AppUser with role USER, username, normalized email and password hash exists and is enabled. The confirmation link is used up and cannot be used again. The visitor is on the login page and can log in (UC-001).
- **On failure:** If validation fails or registration is closed, no account is created. After a failed email (AF-6) or an expired link (AF-8), the account exists but stays disabled and cannot log in. With an email already in use (AF-5), no new account is created and the existing account is unchanged except for the warning email.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Username: 3–20 characters, only letters `A–Z a–z`, digits, `-` and `_`. Unique regardless of case. Like all player identities it is never shown to other players; in games players appear only under their ruler names (UC-011 BR-06). |
| BR-02 | Email: leading and trailing spaces are removed before validation and storage; it must be a syntactically valid address. Unique regardless of case. Never shown to other players. |
| BR-03 | Password: at least 10 characters; no other composition rules. Stored only as a BCrypt hash (Spring Security password encoder) and never logged or shown. |
| BR-04 | Both password fields must be identical. |
| BR-05 | New accounts always get role USER. Granting ADMIN is not part of this use case. |
| BR-06 | An account stays disabled (`enabled = false`) until its email is confirmed. A disabled account cannot log in (UC-001 AF-2); the login page then offers to send a new confirmation link. |
| BR-07 | A confirmation link is valid for 24 hours and can be used once. Only the newest link of an account is valid. Links contain a random token of at least 128 bits; only a hash of the token is stored. |
| BR-08 | Responses must not reveal whether an email address is registered (AF-5). |
| BR-09 | "Send again" is rate-limited per account: at most once per minute and 5 times per day. |
| BR-10 | A daily cleanup deletes accounts that have not been confirmed within 7 days of creation, together with their links. This frees the username and email again. |
| BR-11 | The setting "registration open" is off on a new installation. Only admins can change it (AF-10). |
| BR-12 | The warning email of AF-5 is sent at most once per 24 hours per email address. Further attempts in that time send nothing, and the visitor sees the same page as always (BR-08). |

---

## Tests

Test class: `src/test/java/com/nassoman/aoe/usecases/uc028_visitor_register_account/UC028VisitorRegisterAccount.java`

- [x] Main Flow covered (steps 1–10)
- [x] AF-1, AF-2, AF-3, AF-4, AF-5, AF-6, AF-7, AF-8, AF-9, AF-10 covered
- [x] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06, BR-07, BR-08, BR-09, BR-10, BR-11, BR-12 covered
- [x] The mail server is replaced by a test double that records sent emails; tests read the confirmation link from the recorded email.

---

## UI Surface

- **Sign-up form:** fields username, email, password, repeat password; a "Create account" button; inline error messages per field; a link "Already have an account? Log in".
- **"Check your inbox" page:** names the email address, explains that the link is valid for 24 hours, and has a "Send again" button with feedback.
- **Confirmation page:** shows one of "Account confirmed", "Link expired" (with "Send a new link"), "Already confirmed" or "Link not valid", each with the matching button.
- **Login page (UC-001):** gets a "Create account" link, visible only while registration is open.
- **Landing page:** a public start page with a prominent "Create account" button (visible only while registration is open) and a link to the login page.
- **Admin settings page:** a toggle "Registration open" that saves as soon as it is switched (no save button, so the toggle never shows a state that is not in effect).
- **Technology:** all pages are Vaadin Flow views, like the login page.

| Page | Access |
|------|--------|
| Sign-up form (`/register`) | Anonymous |
| "Check your inbox" (`/register/sent`) | Anonymous |
| Email confirmation (`/register/confirm?token=…`) | Anonymous |
| Landing page (`/`) | Anonymous |
| Admin settings (`/admin/settings`) | Admin |

---

## Prerequisites Outside This Use Case

These changes are needed before or while implementing this use case. They belong to other spec files and are not made here:

- **Data model and migration (V1):** a table for confirmation links (account, token hash, created at, expires at, used at); a table for application settings (for "registration open"); a unique constraint on the email of `app_user` (case-insensitive).
- **Spring Security:** `architecture.md` names it, but it is not yet a dependency in `pom.xml`. It is needed for the password encoder, the anonymous/admin access rules and the disabled-account check at login.
- **Mail:** a mail dependency (Spring Boot mail starter) and SMTP settings from environment variables for production; a local test mail server or test double for development and tests.
- **Scheduled cleanup:** scheduling must be enabled for the daily cleanup job (BR-10).
