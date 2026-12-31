# UC-037: User Changes Their Password or Email Address

---

**Goal:** As a user, I want to change my password and my email address on my account page so that I can keep my account secure and reachable without asking the admin.

**Status:** Implemented
**Date:** 2026-12-31

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** User (any account: player, game master or admin)
- **Secondary actors:** Mail server (SMTP), which delivers the confirmation link and the notices

---

## Preconditions

- The user is logged in (for confirming a new address, see AF-5: no login is needed).

---

## Trigger

The user opens "My account" (UC-036) and fills in "Change password" or "Change email address".

---

## Main Flow

*Password*

1. User enters their current password, a new password and the new password again, and clicks "Change password".
2. System checks the current password and the rules for passwords (BR-02), stores the new password, logs out the account's other sessions (BR-03), sends a notice to the account's email address (BR-04) and confirms on the page. The user stays logged in.

*Email address*

3. User enters the new email address and their current password, and clicks "Change email address".
4. System checks the password and the address (BR-05), stores a pending change and sends a confirmation link to the new address (BR-06). The page says that a link was sent to the new address and that the current address stays in use until the link is clicked. The account page shows the pending address from now on.
5. User clicks the link in the email.
6. System shows "Email address changed": the account's address is the new one, the link is used up, and a notice goes to the old address (BR-07).

---

## Alternative Flows

### AF-1: Wrong current password

**Branches from:** Main Flow step 2 or step 4.
**Condition:** The current password does not match.

1. System shows "The current password is not correct." at the field and changes nothing.

**Returns to:** Main Flow step 1 or step 3.

### AF-2: Invalid input

**Branches from:** Main Flow step 2 or step 4.
**Condition:** A field is empty, the new password breaks a rule, the repetition differs, the new address is not valid, or it is the current address.

1. System shows the problem at the field and changes nothing.

**Returns to:** Main Flow step 1 or step 3.

### AF-3: Address of another account

**Branches from:** Main Flow step 4.
**Condition:** The new address already belongs to another account.

1. System answers exactly as in step 4 (BR-08), but sends no link: it tells the owner of that address that someone tried to use it, at most once a day (as UC-028 BR-12).

**Ends the use case.**

### AF-4: Too many links

**Branches from:** Main Flow step 4.
**Condition:** The last link for this account was sent less than a minute ago (BR-06).

1. System shows "Please wait before requesting another email." and sends nothing.

**Returns to:** Main Flow step 3.

### AF-5: Link expired, used or replaced

**Branches from:** Main Flow step 6.
**Condition:** The link is older than 24 hours, was already used, was replaced by a newer one, or is unknown.

1. System shows that the link can no longer be used and that the user can request a new one on their account page. The address stays as it was.

**Ends the use case.**

### AF-6: Address taken in the meantime

**Branches from:** Main Flow step 6.
**Condition:** Another account got the new address after the link was sent.

1. System shows that the address is now used by another account; the address stays as it was and the link is used up.

**Ends the use case.**

### AF-7: Email cannot be sent

**Branches from:** Main Flow step 2 or step 4.
**Condition:** The mail server fails.

1. Password: the change is kept; the failure is logged. Email address: the page says that the email could not be sent, and the user can try again (the one-minute wait does not apply).

**Returns to:** Main Flow step 3 for the address.

---

## Postconditions

### Success Postconditions

- Password: the account has the new password; its other sessions are logged out; the owner got a notice.
- Email address: after the link, the account has the new address, confirmed; the old address got a notice; no pending change is left.

### Failure Postconditions

- The password and the address are unchanged. An unused pending change stays until it expires or is replaced.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Both changes require the current password. |
| BR-02 | The new password follows the rules of sign-up (UC-028): at least 10 characters, repeated identically. It may not be the current password. |
| BR-03 | After a password change, every other session of the account is logged out; the session that made the change stays logged in. |
| BR-04 | A password change is announced to the account's email address, in the account's language (UC-036 BR-09). |
| BR-05 | The new address follows the rules of sign-up and is stored in lower case; it must differ from the current one. |
| BR-06 | The confirmation link goes to the new address, is valid for 24 hours and only its hash is stored. A new request replaces the account's open link. At most one link a minute per account. |
| BR-07 | The address changes only when the link is clicked. The old address keeps working until then (login by username, password reset, notices). After the change, the old address gets a notice naming the new one only partly (e.g. "g•••@example.org"). |
| BR-08 | The page never tells whether an address belongs to another account. |
| BR-09 | The link works without being logged in, in any browser. |
| BR-10 | The admin can change their own password and address here too. The initial admin setup (UC-029) is not affected. |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 1–6)
- [x] AF-1 … AF-7 covered
- [x] BR-01 … BR-10 covered

---

## UI Surface

- **Account page** (UC-036), below the language: a section "Change password" with "Current password", "New password", "Repeat new password" and the button "Change password"; a section "Change email address" with "New email address", "Current password" and the button "Change email address". While a change is pending, the section shows "Waiting for confirmation of <address>.".
- **Confirmation page:** "Email address changed" with the new address and a link to the start page; or the problem of AF-5 / AF-6.

| Page | Access |
|------|--------|
| My account (`/account`) | Authenticated |
| Confirm new email address (`/account/confirm-email?token=…`) | Public |

---

## Implementation Notes

- Pending changes in a new table of their own (new address, token hash, created, expires, used, invalidated), like `email_confirmation` and `password_reset`: one kind of link can never be used as another.
- Emails are sent after the transaction commits, as in UC-028 and UC-030.
