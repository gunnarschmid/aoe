# UC-018: Player Writes Galactic Media Press and Secret Messages

> Public press for the Galactic Media and private messages to other empires, delivered through the game. Rulebook §0.2, §5, §5.1, §5.2.

---

**Goal:** As a player, I want to publish press and send secret messages to other rulers so that I can negotiate, bluff and coordinate without revealing my identity.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)
- **Secondary actors:** Recipient players

---

## Preconditions

- Game is ACTIVE and the current Turn is OPEN.

---

## Trigger

Player opens the "Press & Messages" section of the order sheet.

---

## Main Flow

1. Actor writes a press text and a signature (their own name or a pseudonym).
2. System counts the lines and shows the limit (8 lines).
3. Actor writes a secret message, picks the recipient empire (by player number or ruler name), and chooses whether to show the sender.
4. Actor optionally marks the message as "express".
5. Actor saves the draft.
6. System stores the press as a NewsItem (source PLAYER, unpublished) and the message as a SecretMessage (undelivered).
7. At evaluation, System publishes the press in the Galactic Media of the new turn and delivers the messages with the new turn report.

---

## Alternative Flows

### AF-1: Press too long

**Branches from:** Main Flow step 2
**Condition:** More than 8 lines.

1. System blocks saving until the text is shortened.
2. Returns to Main Flow step 1.

### AF-2: Express message

**Branches from:** Main Flow step 4
**Condition:** Message is marked "express".

1. System delivers the message to the recipient immediately (visible in their current turn view) instead of with the next report.
2. Continues with Main Flow step 5.

### AF-3: Recipient eliminated

**Branches from:** Main Flow step 3
**Condition:** The recipient empire is ELIMINATED or RESIGNED.

1. System does not offer the empire as a recipient.

---

## Postconditions

- **On success:** Press and messages are queued (or delivered, if express).
- **On failure:** Nothing is queued.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Press is plain text only, at most 8 lines per player per turn. |
| BR-02 | Press is signed with the player's own name or a pseudonym, never with another player's name. The author's empire is stored but shown to no one except the GM. |
| BR-03 | Players' real identities and contact details are confidential; players may choose to share them themselves (e.g. in a message). |
| BR-04 | Secret messages are delivered with the next turn report unless marked express. Express delivery is free of charge (the rulebook's postage fee is out of scope). |
| BR-05 | The GM can read and reject press (UC-025). |

---

## Tests

Test class: `UC018PlayerSendPressAndMessages` (the order sheet, and publishing and delivery in the evaluation, UC-021 step 12).

- [x] Main Flow covered (steps 1–7)
- [x] AF-1, AF-2, AF-3 covered
- [x] BR-01 … BR-05 covered (BR-05: press the GM rejected is not published; the GM's review page is UC-025)

Decisions where the rules are silent (2026-12-23):

- One press text per empire and turn. A line holds up to 80 characters; a longer line counts as several, and empty lines at the end do not count. An empty text removes the press.
- The signature defaults to the ruler's name. It may be at most 50 characters and must not be another empire's ruler name or another player's user name (case ignored). An empty signature shows as "Anonymous".
- Press and messages are not part of the order sheet: writing them leaves a submitted sheet submitted, and they do not count as sent orders.
- Messages have at most 2000 characters and go to one empire each. A queued message can be removed until the deadline; an express message cannot, since it is already delivered. The recipient sees express messages at once in the Press & messages tab and again in the next turn report.
- At evaluation, press still PENDING is published (UC-025 BR-04) and all undelivered messages are delivered.

---

## UI Surface

- Press editor with line counter and signature field.
- Message composer: recipient select, text, "show sender" and "express" toggles; list of queued messages.
- Inbox in the turn report (UC-012).

| Page | Access |
|------|--------|
| Order sheet – Press & messages (`/games/{gameNumber}/orders`, tab "Press & messages") | Authenticated player (own empire, open turn) |
