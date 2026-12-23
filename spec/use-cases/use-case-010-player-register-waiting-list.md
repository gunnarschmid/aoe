# UC-010: Player Registers for a Game (Waiting List)

> A user signs up for a new game or as a stand-by replacement and states home-planet preferences. Rulebook §3.1, §3.3.

---

**Goal:** As a player, I want to put myself on the waiting list for a new game or as a stand-by so that I am placed in a game as soon as a seat is free.

**Status:** Implemented
**Date:** 2026-12-22 (additions 2026-12-23)

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** User who wants to play (any account except the admin)

---

## Preconditions

- The user is logged in (UC-001) and is not the admin (the admin never plays).

---

## Trigger

The user clicks "Join a game" on the start page, which opens the waiting list page (`/waiting-list`).

---

## Main Flow

1. System shows the two lists, "New game" and "Stand-by", each with the number of players waiting, and for each list either the user's own entry with its position or "Join".
2. User clicks "Join" at "New game".
3. System shows the eight home planets (1–8) with their names, in planet order, none of them ranked yet.
4. User ranks the planets they prefer: marks each wanted planet and orders the marked ones by dragging or with the up and down buttons (BR-01).
4a. User may state their game wishes (BR-08): the preferred time between turns in days (1–28, or no preference) and their opinion on early evaluation (UC-020 AF-2): "Yes", "No" or "No preference".
5. User clicks "Join the list".
6. System creates a WAITING entry at the end of the list (BR-05), with one home planet preference per ranked planet and the game wishes.
7. System shows the entry on the list with its position, the ranked planets and the game wishes, plus "Change preferences" and "Withdraw".

---

## Alternative Flows

### AF-1: Fewer than eight preferences

**Branches from:** Main Flow step 4
**Condition:** The user ranks fewer than eight planets, or none.

1. System shows the hint "Unranked planets are assigned by lot." below the planets.
2. Returns to Main Flow step 5; the entry is created with the ranked planets only.

### AF-2: Joining the stand-by list

**Branches from:** Main Flow step 2
**Condition:** The user clicks "Join" at "Stand-by".

1. System asks for confirmation: "As a stand-by player you take over a free seat in a running game. You cannot choose the game or the seat."
2. User clicks "Join the list".
3. System creates a WAITING entry at the end of the stand-by list, without preferences (BR-02).
4. System shows the entry with its position and "Withdraw".
5. Use case ends.

### AF-3: Already waiting

**Branches from:** Main Flow step 1
**Condition:** The user already has a WAITING entry on a list.

1. System shows that entry with its position instead of "Join" (BR-03).
2. Use case continues with AF-4 or AF-5, or ends.

### AF-4: Change preferences

**Branches from:** Main Flow step 7
**Condition:** The user clicks "Change preferences" at their "New game" entry.

1. System shows the eight home planets with the user's current ranking, and the current game wishes.
2. User changes the ranking as in Main Flow step 4 and the game wishes as in step 4a, and clicks "Save".
3. System replaces the entry's preferences and game wishes; the entry keeps its place in the list (BR-04).
4. Returns to Main Flow step 7.

### AF-5: Withdraw

**Branches from:** Main Flow step 7
**Condition:** The user clicks "Withdraw" at an entry and confirms.

1. System sets the entry's status to WITHDRAWN; everyone behind the user moves up one position (BR-05).
2. System shows "Join" for that list again.
3. Use case ends.

### AF-6: Admin

**Branches from:** Trigger
**Condition:** The admin opens `/waiting-list`.

1. System shows the start page instead; the start page shows the admin no "Join a game".
2. Use case ends.

---

## Postconditions

- **On success:** A WAITING entry of the user exists at the end of the chosen list, with the ranked home planets for "New game" and none for "Stand-by". After AF-4 the entry has the new preferences at its old place; after AF-5 it is WITHDRAWN.
- **On failure:** No entry is created and existing entries are unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Preferences are only for home planets 1–8, each planet at most once, ranked in descending priority (rank 1 = most wanted). Ranking none or some of them is allowed (AF-1). |
| BR-02 | Stand-by entries have no planet preferences; the seat is assigned by the game master (UC-024, which also keeps stand-by players out of games they play in or run, and puts a player who declines back at the end of the list). |
| BR-03 | A user has at most one WAITING entry per list, but may wait on both lists at the same time. When the user gets a seat from one list (UC-011, UC-024), the entry on the other list stays until they withdraw it. |
| BR-04 | Changing preferences keeps the entry's place in the list. |
| BR-05 | Lists are first-come, first-served by the time of joining. A user's position is 1 plus the number of WAITING entries on that list that joined earlier, so it moves up when someone ahead withdraws or gets a seat. Joining again after withdrawing starts at the end. |
| BR-06 | Only users can join; the admin never appears on a waiting list (data model, "Roles and Game Membership"). A user can join while playing in or running other games. |
| BR-07 | Other users' entries are not shown, only the number of players waiting on each list. |
| BR-08 | Game wishes exist only on the new-game list and are optional. The time between turns is a whole number of days from 1 to 28; empty means no preference. The early-evaluation opinion is yes, no or no preference. Stand-by entries have no game wishes, because the game they join already has its settings. |
| BR-09 | Game wishes are advice for the game master, who decides the game's settings (UC-011 step 3). Only the game master of the game being set up sees them, next to the player's username; other players never see them (BR-07). |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 1–7)
- [x] AF-1, AF-2, AF-3, AF-4, AF-5, AF-6 covered
- [x] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06, BR-07 covered
- [x] Main Flow steps 4a, 6 and 7 with game wishes; AF-4 changing them
- [x] BR-08 covered; BR-09 for other players (the game master's view of the wishes is UC-011)

---

## UI Surface

- **Start page:** button "Join a game" for logged-in users except the admin.
- **Waiting list page (`/waiting-list`):** one section per list ("New game", "Stand-by") with the number of players waiting and either "Join" or the user's entry: position ("You are number 3 of 5"), ranked home planets for "New game", "Change preferences" and "Withdraw". "Back to start" and "Log out" at the bottom (UC-009 BR-03).
- **Preference picker:** the eight home planets as a list with number and name; a checkbox per planet marks it as ranked, ranked planets come first and can be reordered by dragging or with up and down buttons (for touch and keyboard); a hint for unranked planets (AF-1).
- **Preference picker:** dropping a planet onto a ranked planet gives it that rank; dropping it onto an unranked planet removes it from the ranking. The picker opens in a dialog: "Join the list for a new game" with "Join the list", or "Change preferences" with "Save"; both with "Cancel".
- **Game wishes (in the same dialog, below the planets):** heading "Your wishes for the game" with "The game master decides; your wishes help them choose."; "Time between turns" as a number field in days (1–28, empty = "No preference", helper "1–28 days, or leave it empty", error "Must be 1 to 28 days.", which keeps the dialog open) and "Early evaluation" as a choice of "Yes", "No" and "No preference", with the hint "If all players have sent their orders, the turn is evaluated one hour after the last change instead of waiting for the deadline." On the entry: "Wishes: 7 days between turns · early evaluation: yes" (left out when there are none).
- **Stand-by confirmation:** "Join the stand-by list?" with the text from AF-2, "Join the list" and "Cancel".
- **Withdraw confirmation:** "Withdraw from the list?" with "You lose your place. If you join again later, you start at the end.", "Withdraw" and "Cancel".

| Page | Access |
|------|--------|
| Waiting list (`/waiting-list`) | Logged-in users except the admin (the admin is sent to the start page) |
| Start page (`/`), button "Join a game" | Logged-in users except the admin |
