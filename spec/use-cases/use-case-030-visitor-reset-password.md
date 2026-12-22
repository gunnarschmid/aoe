# UC-030: Visitor Resets a Forgotten Password

**Goal:** As a player or game master who forgot their password, I want to set a new password through a link sent to my email so that I can log in again without help from an admin.

**Status:** Pending
**Date:** 2026-12-22

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Visitor who has an account (player or game master) and is not logged in
- **Secondary actors:** Mail server (sends the reset link and the notification email)

---

## Preconditions

- The visitor is not logged in.
- The visitor's account exists and has an email address (UC-028 or UC-029).

---

## Trigger

The visitor clicks "Forgot password?" on the login page (`/login`), follows the link in the UC-028 sign-up warning email, or opens `/forgot-password` directly.

---

## Main Flow

1. Visitor clicks "Forgot password?" on the login page.
2. System shows a form with the field "Username or email" and a button "Send reset link".
3. Visitor enters their username or email address and clicks "Send reset link".
4. System looks up the account by username or by email (BR-01).
5. System creates a one-time reset link valid for 1 hour (BR-03) and sends it by email to the account's email address.
6. System shows the page "Check your inbox": if an account matches the input, a reset link has been sent to its email address. The page does not say whether an account exists (BR-02).
7. Visitor clicks the link in the email.
8. System checks the link and shows a form with the fields "New password" and "Repeat password" and a button "Set password".
9. Visitor enters the new password twice and clicks "Set password".
10. System validates the password (BR-05), stores its BCrypt hash, invalidates this and all other open reset links of the account, confirms and enables an account whose email was not yet confirmed (BR-06), logs out all other sessions of the account (BR-07) and sends the email "Your password was changed" (BR-08).
11. System shows "Password changed" with a button "Go to login" (UC-001).

---

## Alternative Flows

### AF-1: Already logged in

**Branches from:** Main Flow step 1
**Condition:** The visitor is logged in.

1. System forwards the visitor to the start page (`/`).
2. Use case ends.

### AF-2: Field empty

**Branches from:** Main Flow step 3
**Condition:** The field "Username or email" is empty or contains only spaces.

1. System shows "Enter your username or email address." at the field and sends nothing.
2. Returns to Main Flow step 3.

### AF-3: No matching account

**Branches from:** Main Flow step 4
**Condition:** No account has this username or email address.

1. System sends nothing.
2. System shows the same "Check your inbox" page as in Main Flow step 6 (BR-02).
3. Use case ends.

### AF-4: Email cannot be sent

**Branches from:** Main Flow step 5
**Condition:** The mail server rejects the message or cannot be reached.

1. System keeps the reset link and logs the error for the admin.
2. System shows the same "Check your inbox" page as in Main Flow step 6; an error message would reveal that the account exists (BR-02).
3. The visitor can continue with AF-5.

### AF-5: Send again

**Branches from:** Main Flow step 6
**Condition:** The visitor clicks "Send again" on the "Check your inbox" page.

1. System checks the rate limit (BR-04).
2. Within the limit and with a matching account, system creates a new reset link, invalidates the older ones (BR-03) and sends it.
3. System shows "If an account matches, we have sent a new link." in every case: with or without a matching account, within or over the limit, and when the mail server fails (BR-02).
4. Returns to Main Flow step 7.

### AF-6: Link expired

**Branches from:** Main Flow step 8
**Condition:** The link is the newest of its account and unused, but older than 1 hour.

1. System shows "Link expired" with the text "This link has expired. Request a new one." and a button "Send a new link".
2. Visitor clicks "Send a new link".
3. System sends a new link to the account's email address, subject to the rate limit (BR-04), and shows "If an account matches, we have sent a new link."
4. Returns to Main Flow step 7.

### AF-7: Link not valid

**Branches from:** Main Flow step 8
**Condition:** The link has been used, has been replaced by a newer link, or is unknown or incomplete.

1. System shows "Link not valid" with the text "This link is not valid. It may have been used already or replaced by a newer one." and a link "Request a new link" to `/forgot-password`.
2. Use case ends.

### AF-8: Password invalid

**Branches from:** Main Flow step 10
**Condition:** The new password breaks BR-05.

1. System shows the error at the field: "Password must be at least 10 characters long.", "Repeat the password." or "The passwords do not match."
2. System clears both password fields. The password and the link are unchanged; the link stays valid until it expires.
3. Returns to Main Flow step 9.

### AF-9: Account disabled by an admin

**Branches from:** Main Flow step 11
**Condition:** The account had its email confirmed and was disabled afterwards by an admin.

1. System has changed the password as in Main Flow step 10, but the account stays disabled (BR-06).
2. System shows "Password changed" with the text "Your account is not active. Contact the administrator." instead of the button "Go to login".
3. Use case ends.

---

## Postconditions

- **On success:** The account has the BCrypt hash of the new password; the used link and all other reset links of the account are invalid; an account with an unconfirmed email is confirmed and enabled, an admin-disabled account stays disabled; all other sessions of the account are logged out; the notification email has been sent.
- **On failure:** The password is unchanged. A reset link that was not used stays valid until it expires or is replaced. No page has revealed whether an account exists.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | The input matches an account by username, regardless of case, or by email address, trimmed and regardless of case (as stored by UC-028 BR-01, BR-02). |
| BR-02 | No page and no response reveals whether an account exists for the input: "Check your inbox" and "Send again" look the same for known and unknown input, within and over the rate limit, and when the email cannot be sent. |
| BR-03 | A reset link is valid for 1 hour and can be used once. Only the newest reset link of an account is valid; creating one invalidates the older ones. Links contain a random token of at least 128 bits; only a hash of the token is stored. Reset links are separate from the confirmation links of UC-028: one kind cannot be used as the other. |
| BR-04 | Sending reset links is rate-limited per account: at most once per minute and 5 times per day, counting the first link. Over the limit nothing is sent, and the visitor sees the same page as always (BR-02). |
| BR-05 | The new password follows UC-028 BR-03 and BR-04: at least 10 characters, no other composition rules, both fields identical. Stored only as a BCrypt hash and never logged or shown. |
| BR-06 | Using a reset link proves control of the email address: an account whose email was never confirmed (UC-028) becomes confirmed and enabled, and its open confirmation links become invalid. An account that was disabled by an admin after confirmation stays disabled. |
| BR-07 | After a successful reset, every other session of the account is logged out. |
| BR-08 | After a successful reset, the system sends "Your password was changed" to the account's email address, with a note to contact the administrator if the owner did not do this. |
| BR-09 | Links go only to the email address stored on the account. These pages never show a username or an email address. |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [ ] Main Flow covered (steps 1–11)
- [ ] AF-1, AF-2, AF-3, AF-4, AF-5, AF-6, AF-7, AF-8, AF-9 covered
- [ ] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06, BR-07, BR-08, BR-09 covered
- [ ] The mail server is replaced by the test double of UC-028 that records sent emails; tests read the reset link from the recorded email.

---

## UI Surface

- **Login page (UC-001):** gets a link "Forgot password?" below the login form, always visible.
- **Request form:** one field "Username or email", a button "Send reset link", an inline error message at the field, and a link "Back to login".
- **"Check your inbox" page:** explains that a reset link has been sent if an account matches, that the link is valid for 1 hour, and offers "Send again" with feedback.
- **New password page:** fields "New password" (helper text "At least 10 characters") and "Repeat password", a button "Set password", inline error messages per field. Instead of the form it shows "Password changed", "Link expired" or "Link not valid", each with the matching button or link.
- **Layout:** the same public page layout as the login page and the UC-028 pages.
- **Technology:** all pages are Vaadin Flow views, like the login page and the UC-028 pages. This deviates from `architecture.md`, which assigns public pages to React (Hilla).

| Page | Access |
|------|--------|
| Request form (`/forgot-password`) | Anonymous |
| "Check your inbox" (`/forgot-password/sent`) | Anonymous |
| New password and result (`/reset-password?token=…`) | Anonymous |

---

## Prerequisites Outside This Use Case

These changes are needed before or while implementing this use case. They belong to other spec files and are not made here:

- **Data model and migration (V5):** storage for reset links (account, token hash, created at, expires at, used at, invalidated at), either a new table or a purpose column on `email_confirmation`; `datamodel.md` must describe it.
- **Spring Security:** a session registry, so that the other sessions of an account can be found and ended (BR-07).
- **UC-001:** the login page gets the link "Forgot password?".
- **UC-028:** the sign-up warning email (AF-5) should link to `/forgot-password` next to the login link.
