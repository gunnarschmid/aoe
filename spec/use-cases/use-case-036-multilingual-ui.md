# UC-036: User Reads the Application in Their Language

---

**Goal:** As a visitor or user, I want to read the application in my language, English or German, so that I understand pages, reports, news and emails without translating them myself.

**Status:** Implemented
**Date:** 2026-12-31

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** User (any account: player, game master or admin) choosing a language; Visitor reading in the browser's language
- **Secondary actors:** Mail server (SMTP), which delivers emails in the recipient's language (BR-09)

---

## Preconditions

- For choosing a language (Main Flow): the user is logged in.
- For the browser language (AF-1): none.

---

## Trigger

The user opens "My account" from the start page and picks a language; or a visitor opens any public page.

---

## Main Flow

1. User clicks "My account" on the start page.
2. System shows the account page: username and email, and the language select with the language currently in effect selected (BR-04).
3. User picks another language.
4. System stores it with the account at once, without a separate save step, and shows the page again in that language with a confirmation (BR-05).
5. User goes to any other page.
6. System shows every page in that language: texts, labels, buttons, messages, validation errors, dates and numbers (BR-02, BR-06), the turn report including combat results, and the system items of the Galactic Media (BR-07).
7. On every later login, on any device, System uses the stored language (BR-04).

---

## Alternative Flows

### AF-1: Visitor or user without a stored language

**Branches from:** Main Flow step 6
**Condition:** No one is logged in, or the account has no stored language (accounts from before this use case).

1. System takes the first of the browser's preferred languages that it offers; if it offers none of them, English (BR-03).
2. System shows every page in that language as in step 6.
3. Use case ends.

### AF-2: Sign-up stores the browser language

**Branches from:** UC-028 Main Flow, when the account is created
**Condition:** A visitor creates an account.

1. System stores the language the visitor is reading in (AF-1) with the new account and sends the confirmation email in it (BR-09).
2. The new user can change it as in the Main Flow.
3. Use case ends.

### AF-3: Missing translation

**Branches from:** Main Flow step 6
**Condition:** A text has no German translation.

1. System shows the English text instead; it never shows an internal key (BR-12).
2. Returns to Main Flow step 6.

---

## Postconditions

- **On success:** The account's language is stored; all pages, news and emails for this user are in that language from then on.
- **On failure:** Nothing is stored; the user keeps reading in the language in effect before.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | The application offers English and German. English is the default and the fallback. A further language is added with translation files only. |
| BR-02 | The game's technical terms and abbreviations stay as they are in every language, as in the rulebook: PL, A, GIP, SP, PDU, HD, FP, OP, RP, FY, TY, FI, TR, FM%, TM%, PM%, PP, PV, AS, DS, AF, DF, AD, GNP, FUEL, ORE, RARE, the stages D … D+3, the feature names "Galactic Media" and "Hall of Fame", and the name "Ashes of Empire". Names are never translated: planets, rulers, empires, usernames, games, and what players and game masters write (press, secret messages, edited news). |
| BR-03 | A visitor reads in the first of the browser's preferred languages (in the browser's order) that the application offers; otherwise in English. |
| BR-04 | A logged-in user reads in the account's language. An account without one (created before this use case) follows the browser as in BR-03. The language select shows the language in effect. |
| BR-05 | A language change is stored at once and applies to the page immediately; other open tabs switch on their next page load. |
| BR-06 | Dates, times and numbers are written the way the language writes them (e.g. "Fri 1 Jan 2027, 15:00" / "Fr. 1. Jan. 2027, 15:00"), still in the browser's time zone. |
| BR-07 | System items of the Galactic Media (UC-021, UC-003, UC-024 and others) are stored as a message with its parameters, in addition to the English text, and each reader sees them in their own language. Items stored before this use case are shown as stored. Items written by players or the game master are shown as written. |
| BR-08 | Bots (UC-034) and the evaluation keep working with the English text of the news; translation never changes the game. |
| BR-09 | Emails are written in the recipient's language: the account's language, or English for an account without one. The sign-up confirmation (UC-028) and the password reset (UC-030) for an account without a language use the language the requester reads in. |
| BR-10 | The language select lists every offered language under its own name ("English", "Deutsch"). |
| BR-11 | The account page is open to every logged-in user, the admin included. |
| BR-12 | Every text has an English version; a missing German text falls back to the English one. A test checks that both languages define the same texts. |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 1–7)
- [x] AF-1, AF-2, AF-3 covered
- [x] BR-01 … BR-12 covered

---

## UI Surface

- **Account page:** the page title "My account", the username and email (read-only), and a "Language" select with the offered languages under their own names. Changing it saves at once and shows a short confirmation in the new language. A link back to the start page and "Log out".
- **Start page:** a "My account" button for every logged-in user.
- **Every page:** all texts in the language in effect; the abbreviations and names of BR-02 unchanged.

| Page | Access |
|------|--------|
| My account (`/account`) | Authenticated |

---

## Implementation Notes

- Translations in resource bundles, English as the base bundle and German beside it, served through the framework's translation provider; the provider never falls back to the server's own default locale.
- The account's language is a new nullable column of the user (a new migration).
- System news: a message key and its parameters are stored with the item (a new migration); parameters that are themselves translatable (e.g. "the neutrals") are stored as keys too.
