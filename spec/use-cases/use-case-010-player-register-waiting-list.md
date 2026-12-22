# UC-010: Player Registers for a Game (Waiting List)

> A user signs up for a new game or as a stand-by replacement and states home-planet preferences. Rulebook §3.1, §3.3.

---

**Goal:** As a player, I want to put myself on the waiting list for a new game or as a stand-by so that I am placed in a game as soon as a seat is free.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** User who wants to play (any account except the admin)

---

## Preconditions

- User is authenticated and is not the admin (the admin never plays).
- User has no WAITING entry on the chosen list yet.

---

## Trigger

Player opens "Join a game" and chooses "New game" or "Stand-by".

---

## Main Flow

1. System shows both lists with their current length and the player's would-be position.
2. Actor chooses the list type (NEW_GAME or STANDBY).
3. For NEW_GAME, System shows the eight home planets (1–8) with their names.
4. Actor orders up to eight preferred home planets.
5. Actor confirms.
6. System creates a WaitingListEntry at the end of the list, plus one HomePlanetPreference per ranked planet.
7. System shows the entry with its position.

---

## Alternative Flows

### AF-1: Fewer than eight preferences

**Branches from:** Main Flow step 4
**Condition:** Actor ranks fewer than eight planets.

1. System accepts the entry and shows a hint: "Unranked positions will be assigned by lot."
2. Returns to Main Flow step 6.

### AF-2: Already waiting

**Branches from:** Main Flow step 2
**Condition:** User already has a WAITING entry on that list.

1. System shows the existing entry and offers "Withdraw".
2. Use case ends.

### AF-3: Withdraw

**Branches from:** Main Flow step 7
**Condition:** Actor clicks "Withdraw".

1. System sets the entry status to WITHDRAWN and moves everyone behind it up one position.
2. Use case ends.

---

## Postconditions

- **On success:** A WAITING entry exists at the end of the chosen list.
- **On failure:** No entry is created.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Preferences are only for home planets 1–8, each planet at most once, ranked in descending priority. |
| BR-02 | Stand-by entries have no planet preferences; the seat is assigned by the system (UC-024). |
| BR-03 | A stand-by player is never assigned to a game in which they already play or which they run as its game master. |
| BR-04 | A player who declines a stand-by seat is put back at the end of the stand-by list. |
| BR-05 | Lists are ordered first-come, first-served by created_at. |

---

## Tests

- [ ] Main Flow covered (steps 1–7)
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-05 covered

---

## UI Surface

- Waiting list page: the two lists with lengths, own entry and position, a Withdraw button.
- Preference picker: drag-to-rank list of the 8 home planets.

| Page | Access |
|------|--------|
| Waiting list | Authenticated |
