# UC-029: System Creates the Initial Admin Account

**Goal:** As the operator of an installation, I want the application to create the first admin account from configuration when it starts so that someone can log in and manage the game without any manual database work.

**Status:** Implemented
**Date:** 2026-12-22

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** System (application startup)
- **Secondary actors:** Operator, who sets the environment variables before the first start and logs in afterwards (UC-001)

---

## Preconditions

- The database migrations have run (the application starts with an up-to-date schema).
- No account with role ADMIN exists.

---

## Trigger

The application starts.

---

## Main Flow

1. Operator sets `AOE_ADMIN_USERNAME`, `AOE_ADMIN_EMAIL` and `AOE_ADMIN_PASSWORD` and starts the application.
2. System finds that no account with role ADMIN exists.
3. System validates the three values (BR-02).
4. System creates an account with role ADMIN, `enabled = true`, the given username and normalized email, and the BCrypt hash of the password.
5. System logs "Initial admin account '<username>' created", without the password or email.
6. System finishes starting.
7. Operator logs in with the given username and password (UC-001).

---

## Alternative Flows

### AF-1: An admin already exists

**Branches from:** Main Flow step 2
**Condition:** At least one account with role ADMIN exists.

1. System creates nothing and ignores the three variables, even if they are set or have changed.
2. If the variables are set, System logs a hint that they are no longer needed and can be removed.
3. Continues with Main Flow step 6.

### AF-2: Variables not set

**Branches from:** Main Flow step 2
**Condition:** No admin exists and none of the three variables is set.

1. System creates nothing.
2. System logs a warning: "No admin account exists. Set AOE_ADMIN_USERNAME, AOE_ADMIN_EMAIL and AOE_ADMIN_PASSWORD and restart to create one."
3. Continues with Main Flow step 6.

### AF-3: Incomplete or invalid values

**Branches from:** Main Flow step 3
**Condition:** Only some of the three variables are set, or a value breaks BR-02.

1. System creates nothing.
2. System stops the startup with an error that names each missing or invalid variable and the rule it breaks, without showing the password.
3. Use case ends; the application does not run until the operator fixes the values.

### AF-4: Username or email already used

**Branches from:** Main Flow step 4
**Condition:** A PLAYER account with the same username or email exists (compared regardless of case).

1. System creates nothing and does not change the existing account.
2. System stops the startup with an error saying that the username or email is already used by another account.
3. Use case ends.

### AF-5: Development admin

**Branches from:** Main Flow step 1
**Condition:** The application runs in development (the development admin is switched on, BR-05) and none of the three variables is set.

1. System finds that no account with role ADMIN exists.
2. System creates the development admin: username `admin`, password `admin`, email `admin@localhost`, role ADMIN, enabled.
3. System logs a warning: "Development admin 'admin' created with password 'admin'. Never use this in production."
4. Continues with Main Flow step 6.

---

## Postconditions

- **On success:** Exactly one ADMIN account exists, created from the variables (or, in development, the development admin). It can log in immediately. No password appears in the log or in the database except as a hash.
- **On failure:** No account is created and existing accounts are unchanged. With AF-3 and AF-4 the application does not start; with AF-2 it starts without an admin.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | The initial admin is created only while no account with role ADMIN exists. Once one exists, the variables never change, rename or reset any account. |
| BR-02 | The values follow the same rules as self sign-up (UC-028): username 3–20 characters of `A–Z a–z 0–9 - _`, valid email, password at least 10 characters. Username and email are unique regardless of case. |
| BR-03 | The password is stored only as a BCrypt hash and never logged; error messages never show it. The email is not logged either. |
| BR-04 | The variables are read from the environment only, never from a committed file. Operators are advised to remove `AOE_ADMIN_PASSWORD` after the first successful start. |
| BR-05 | The development admin (AF-5) is switched on only in the development configuration and switched off in production. Independently of that setting, it is never created on a MariaDB database, so a misconfigured production server cannot end up with `admin`/`admin`. |
| BR-06 | Creating the account and checking that no admin exists happen in one transaction, so two instances starting at the same time cannot create two initial admins (the unique username key rejects the second). |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 2–7)
- [x] AF-1, AF-2, AF-3, AF-4, AF-5 covered
- [x] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06 covered

---

## UI Surface

This use case has no page of its own. It runs at startup; its only visible results are log messages and the possibility to log in on the login page (UC-001).

| Page | Access |
|------|--------|
| Login page (UC-001), used to verify the created account | Anonymous |
