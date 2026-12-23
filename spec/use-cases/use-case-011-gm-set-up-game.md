# UC-011: Game Master Sets Up a New Game (Turn 0)

> The admin creates a game and assigns its game master (UC-031). The game master then fills the eight seats from the waiting list, starts the game and generates the starting position ("Auswertung Runde 0"). Rulebook §0.1, §3.2, §8. Replaces UC-002 (superseded).

---

**Goal:** As the game master of a new game, I want to fill it with eight waiting players and start it so that each receives their starting position and can submit the first turn.

**Status:** Pending
**Date:** 2026-12-22 (additions 2026-12-23)

> **Additions of 2026-12-23 (pending):** the players' game wishes on the set-up page, the days between turns and the early-evaluation switch (Main Flow steps 1–3 and 5, AF-2, BR-12, BR-13). Everything else is implemented and tested.

---

## Actors

- **Primary actor:** Game Master of the game
- **Secondary actors:** Players on the NEW_GAME waiting list

---

## Preconditions

- The admin has created the game (UC-031): it has a game_number and a name, status SETUP, and this user as its game master (Game.game_master_user_id).
- At least eight WAITING entries of users other than the game master exist on the NEW_GAME list.
- Reference data (PlanetTemplate, PlanetDistance) is loaded.

---

## Trigger

GM clicks "Set up game" on the administration page of the game.

---

## Main Flow

1. System proposes the first eight players of the NEW_GAME list, skipping the game master's own entry (BR-07). Each waiting player is shown with their game wishes (UC-010 step 4a): preferred days between turns and early-evaluation opinion.
2. GM confirms or swaps players: unticking a proposed player and ticking another waiting one swaps them. Exactly eight must be chosen. System sums up the wishes of the chosen eight and updates the summary with every change (BR-12): "Days between turns: 5–14, median 7 (6 wishes)" and "Early evaluation: 5 yes, 2 no, 1 no preference".
3. GM decides the game settings (BR-13): the days between turns (1–28; proposed: the median wish of the chosen players, rounded down, or 7 without wishes), early evaluation on or off (proposed: on if more chosen players said yes than no), and the first deadline (ZAT; proposed: the days between turns ahead at 20:00, in the GM's browser time zone, and moved along when the GM changes the days until the GM edits the deadline). GM picks the neutral planet strategy (UC-026; default CLASSIC, or Random), then clicks "Start game".
4. System assigns home planets 1–8 by honouring preferences in list order; conflicts and empty slots are decided by lot (BR-10).
5. System sets the game to status ACTIVE with current_turn_number 0 and stores the days between turns and the early-evaluation switch with the game.
6. System creates eight Empires (player_number = home planet number) and marks the waiting entries ASSIGNED, which takes the players off the waiting list (BR-11).
7. System creates Turn 0 (EVALUATED) and Turn 1 (OPEN, with the deadline).
8. System copies all 40 PlanetTemplates into PlanetTurnStates for Turn 0: planets 1–8 owned by their empire, 9–16 owned by empires 1–8 as origin colonies, 17–40 neutral. Each planet's `gip_high_water` is set to its starting GIP, and each neutral planet gets its strategy (UC-026).
9. System creates the EmpireTurnStates for Turn 0: home planet = player number, PP 0, FM% 100, TM% 100, and the default names "Ruler N" and "Empire N" (N = player number) until the player renames them (UC-017).
10. System creates PoliticalRelations for Turn 0 with every pair at 1.
11. System creates an initial fleet in orbit for every planet that has initial FI/TR.
11a. System computes the GNP table of Turn 0 (UC-023 Main Flow steps 2–3), shown in the first turn report (UC-012).
12. System opens the GAME_LENGTH vote (10–30) and publishes a Galactic Media item (SYSTEM, VOTE, published) that announces the game and reminds players of the vote.
13. System shows the game page; all eight players can now see their Turn 0 report (UC-012).

---

## Alternative Flows

### AF-1: Not enough players

**Branches from:** Main Flow step 1
**Condition:** Fewer than eight WAITING entries of users other than the game master.

1. System disables "Start game" and shows how many players are missing.
2. Use case ends.

### AF-2: Deadline in the past

**Branches from:** Main Flow step 3
**Condition:** The deadline is not in the future, or the days between turns are missing or outside 1–28.

1. System shows a validation error at the field.
2. Returns to Main Flow step 3.

### AF-3: Additional rule questions

**Branches from:** Main Flow step 12
**Condition:** GM adds further questions (e.g. deadline rhythm, rule deviations).

1. GM enters the questions in "Rule questions", one per line, at most 500 characters each; blank lines are ignored.
2. System creates one RULE_QUESTION vote per question, answered yes or no (values 0–1), and the Galactic Media item mentions them.
3. Returns to Main Flow step 13.

### AF-4: Waiting list changed meanwhile

**Branches from:** Main Flow step 3
**Condition:** A chosen player is no longer WAITING when the GM clicks "Start game" (withdrawn, or seated in another game).

1. System shows "The waiting list has changed. Check the players again." and reloads the page with a fresh proposal.
2. Returns to Main Flow step 1. Nothing has been created.

### AF-5: Game already started

**Branches from:** Main Flow step 3
**Condition:** The game is no longer in SETUP, e.g. it was started in another browser tab.

1. System shows "The game has already been started." on the game administration page.
2. Use case ends; nothing is created twice.

---

## Postconditions

- **On success:** An ACTIVE game with 8 empires, a complete Turn 0 snapshot and an OPEN Turn 1 exists.
- **On failure:** The game stays in SETUP; no empires, turns or snapshots are created; waiting entries are unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | A game always starts with exactly 8 empires. |
| BR-02 | Game numbers are unique and sequential; the admin's creation of the game assigns it (UC-031 BR-04). |
| BR-03 | Every planet starts with 3 FP, 3 OP, 3 RP, 30 FUEL, 30 ORE, 30 RARE, 6 FY and 3 TY, plus its individual A, PR, PDU, FI and TR from the planet table. |
| BR-04 | Home planets start with PM% 150; all other planets start with PM% 100. |
| BR-05 | All PVs between empires start at 1; PV to neutral is 0 and cannot be changed. |
| BR-06 | Players' identities are visible only to the GM; other players see only ruler names. |
| BR-07 | The game master never gets a seat in their own game: their own waiting entry is not proposed, cannot be swapped in, and stays WAITING. The admin is never on a waiting list. |
| BR-08 | Only the game's own game master can set it up and start it; the game master of another game cannot. |
| BR-09 | The admin can open the game's administration page and set-up page read-only: they see the same data but cannot change anything, so "Set up game", "Start game" and all fields are not available to them. Any other user who is not the game's game master gets "not found", so game numbers reveal nothing. |
| BR-10 | Home planets: the chosen players are taken in waiting-list order; each gets their most wanted home planet that is still free. Players left without one (no wishes, or all wishes taken) get the remaining planets by lot. All random draws of the start (lot, RANDOM strategy, turn seeds) come from the game's random seed. |
| BR-11 | Players who get a seat leave the waiting list: their entry becomes ASSIGNED and no longer counts for the list or the positions of the others. They may join a list again at any time, at its end (UC-010). |
| BR-12 | The wish summary counts only the eight chosen players. Players without a wish are counted as "no preference" and left out of the range and median. Other users never see the wishes (UC-010 BR-09). |
| BR-13 | The game master decides the settings; the wishes are only a proposal. The days between turns become the default for every following turn: each new deadline is the time the previous evaluation finished plus that many days (UC-021 step 13). The game master can change both settings while the game runs (UC-020). |

---

## Tests

- [x] Main Flow covered (steps 1–13)
- [x] AF-1, AF-2, AF-3, AF-4, AF-5 covered
- [x] BR-01 … BR-11 covered
- [ ] Main Flow steps 1–3 and 5 with game wishes and settings; AF-2 for the days between turns
- [ ] BR-12, BR-13 covered

---

## UI Surface

- Game set-up page (`/games/N/setup`): the waiting players with number, username and home planet wishes, the first eight ticked; "N of 8 players chosen."; a wish column per player ("7 days · early: yes", or "–") and the wish summary for the chosen eight; "Days between turns" (number field, 1–28); "Evaluate early when all orders are in" (checkbox, with the hint "One hour after the last change, if all players have submitted."); first deadline (date and time, with the time zone shown); neutral planets as a choice of the registered strategies with a short description each, plus Random; optional rule questions; "Start game"; "Back to the game" and "Log out". After the start the GM lands on the game administration page with "Game N started."
- Game administration page (`/games/N/admin`): number and name, status and game master; while in SETUP a hint and "Set up game"; once running also current turn, next deadline, days between turns, early evaluation on or off and neutral strategy, and the eight empires with player number, ruler, home planet and player (username, BR-06). "My games" (GM) or "All games" (admin) and "Log out". The admin also sees "You see this game read-only. Only its game master can change it."
- "My games as game master" (`/games`): the games the user runs with number, name and status, each leading to its administration page. The start page offers "My games as game master" to users who run at least one game. The admin is sent to the Games page, whose game names link to the administration pages (BR-09).

| Page | Access |
|------|--------|
| Game administration (`/games/N/admin`), game set-up (`/games/N/setup`) | Game master of the game; the admin read-only (BR-09); everyone else "not found" |
| My games as game master (`/games`) | Any logged-in user except the admin; lists only the games they run |
