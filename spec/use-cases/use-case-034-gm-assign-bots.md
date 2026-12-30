# UC-034: Game Master Assigns Bots to Seats

> Computer players ("bots") hold seats like human players. Unlike the neutral planets (UC-027), they play an empire with the same information and the same orders as a player, and they try to win.

---

**Goal:** As a game master, I want to give seats of my game to bots that see only what a player sees, give orders like a player and try to win, so that a game can run with fewer than eight human players.

**Status:** Implemented
**Date:** 2026-12-27

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Game master of the game
- **Secondary actors:** The system's bots (each plays one empire); Mail server (emails to the game master, AF-6)

---

## Preconditions

- The user is logged in and is the game master of the game (UC-031).
- For the main flow: the game is in set-up (UC-011). For AF-1 … AF-4: the game is running.
- At least one bot type is registered (AF-8).

---

## Trigger

The game master sets a seat to "Bot" on the set-up page, or uses a bot action at a seat on the game page.

---

## Main Flow

1. On the set-up page (UC-011), the game master chooses fewer than eight waiting-list players and sets each remaining seat to "Bot", picking a bot type for it (BR-07).
2. System shows the eight seats with the chosen players and bots and keeps "Start game" disabled until there are exactly eight (BR-01).
3. Game master starts the game.
4. System creates the game as in UC-011. The humans get their home planets as in UC-011 BR-10; the bots get the home planets left free, decided by lot. A bot's empire has no user account; the empire records its bot type instead.
5. As soon as a turn opens, each active bot reads the latest turn report of its own empire, exactly what its player would see (BR-02), including received secret messages, spy reports and the Galactic Media, and decides its orders (BR-03, BR-04).
6. System saves and submits the bot's order sheet through the same checks as a player's (UC-006, UC-013 … UC-019). An order that would be rejected for a player is rejected for the bot, so the bot submits only valid orders.
7. The evaluation (UC-021) treats the bot's orders like everyone else's.

---

## Alternative Flows

### AF-1: Give a vacant seat to a bot

**Branches from:** Main Flow step 1 (running game)
**Condition:** On the game page the game master clicks "Give to bot" at a vacant seat (UC-024).

1. System asks for the bot type.
2. Game master picks a type and confirms.
3. System withdraws an open stand-by offer for that seat (UC-024 AF-5, without passing it on) and puts the bot into the seat as ACTIVE.
4. System publishes the news "A new ruler has taken over the empire of <ruler>." as for a stand-by player (UC-024), without saying that it is a bot (BR-05).
5. Continues with Main Flow step 5 for the open turn.

### AF-2: Replace a human with a bot

**Branches from:** Main Flow step 1 (running game)
**Condition:** The game master clicks "Replace with bot" at a seat the game master may remove (UC-024 BR-01, BR-07: two missed turns in a row, or a disabled account).

1. System asks for the bot type and for confirmation.
2. Game master picks a type and confirms.
3. System removes the player as in UC-024 Main Flow step 3 (the seat departure is recorded, the open turn's draft is dropped) and puts the bot into the seat, without offering it to stand-by players.
4. Continues with AF-1 step 4.

### AF-3: Hand a bot's seat to a human

**Branches from:** Main Flow step 5 (running game)
**Condition:** The game master clicks "Remove bot" at a bot's seat and confirms.

1. System drops the bot's order sheet of the open turn and makes the seat VACANT.
2. System offers the seat to the first eligible stand-by player (UC-024 Main Flow step 4), or leaves it vacant (UC-024 AF-3).
3. Use case ends.

### AF-4: Change a bot's type

**Branches from:** Main Flow step 5 (running game)
**Condition:** The game master picks another bot type at a bot's seat.

1. System stores the new type.
2. The new type decides the open turn's orders again and replaces the sheet (Main Flow steps 5–6).
3. Use case ends.

### AF-5: Turn being evaluated

**Branches from:** AF-1 … AF-4
**Condition:** The open turn is being evaluated.

1. System refuses with "The turn is being evaluated. Try again in a moment." and changes nothing.
2. Use case ends.

### AF-6: The bot fails

**Branches from:** Main Flow steps 5–6
**Condition:** An error or the time limit (BR-10) stops the bot before it has submitted its orders.

1. System keeps the orders the bot saved so far and submits them; if there are none, the empire has no orders this turn and is evaluated like any empire without orders (UC-021).
2. System logs the error and emails the game master which seat's bot failed in which turn.
3. The bot tries again at the next turn. A failure never counts as a missed turn (BR-06).

### AF-7: Bot's empire eliminated

**Branches from:** Main Flow step 5
**Condition:** The bot's empire has been eliminated (UC-023).

1. The bot gives no more orders. Its seat stays a bot seat for the final standings.
2. Use case ends.

### AF-8: No bot type registered

**Branches from:** Main Flow step 1, AF-1, AF-2
**Condition:** The application has no bot type.

1. System does not offer "Bot", "Give to bot" or "Replace with bot".
2. Use case ends.

---

## Postconditions

- **On success:** The seat is held by a bot of the chosen type. Every open turn has a submitted order sheet for every active bot (or AF-6 applies). The bot's empire appears to other players like any other empire.
- **On failure:** The seat and its orders are unchanged (AF-5, AF-8).

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | A game always has exactly 8 empires (UC-011 BR-01). Any number of them, from 0 to 8, may be bots. |
| BR-02 | A bot knows only what its own player would know: its empire's turn reports (all tabs of UC-012), its order sheet, and the rulebook's planet table and galaxy map, which are the same in every game. It never reads other empires' orders or snapshots, the game master's pages, or which other empires are bots. It may remember what it saw in its own earlier reports. |
| BR-03 | A bot acts only through player orders, checked like a player's: production, flights, cargo (UC-013 … UC-015), political relations (UC-016), special orders including renaming its ruler and empire in its first turn (UC-017), press and secret messages (UC-018) and votes (UC-019). It has no other powers. |
| BR-04 | Bots try to win: by GNP rank at the turn limit and by planet victory (UC-023). Unlike neutral planets (UC-027) they produce, colonise, trade, ally and attack with that goal. They read secret messages sent to them and may let them sway their diplomacy, and may reply. |
| BR-05 | Only the game master, and the admin read-only, see which seats are bots and of which type. Players see only ruler names (UC-011 BR-06); news, reports, press and messages never reveal a bot. |
| BR-06 | Bots are ranked in the final standings and can win the game. They get no Hall of Fame entry. A bot never counts missed turns (UC-024 BR-01). |
| BR-07 | Bot types are pluggable components with a unique key, a name and a description, like neutral strategies (UC-027 BR-07). New types are added by registering a component; the data model does not change. |
| BR-08 | A bot's decisions depend only on what it knows and a random seed derived from game, seat and turn, so the same report gives the same orders (testable and reproducible). |
| BR-09 | Bot press and messages are written in a ruler's voice and never say that the author is a bot. |
| BR-10 | A bot has a time limit per turn (default 120 seconds); a bot that exceeds it fails (AF-6). Bots run one after another and never delay a human's actions. |
| BR-11 | Only the game's own game master assigns, replaces, removes and changes bots (UC-011 BR-08), not while a turn is being evaluated (AF-5). |
| BR-12 | Bots receive no emails. What a player learns only by email, such as a rejected press item (UC-025), a bot learns only as far as its turn report shows it. Emails to the game master about a seat (e.g. missed turns, UC-024) are never sent for a bot seat, except the failure notice of AF-6. |

---

## Tests

- [x] Main Flow covered (steps 1–7), including a game with 8 bots and none
- [x] AF-1 … AF-8 covered
- [x] BR-01 … BR-12 covered

---

## UI Surface

- **Set-up page:** each of the eight seats can be a waiting-list player or "Bot" with a bot-type selection showing each type's name and description. The seat count includes bots.
- **Game page, empires table:** a bot seat shows "Bot · <type>" where a player's username would be, and no email. Actions: "Give to bot" (vacant seat), "Replace with bot" (removable player), "Change bot type" and "Remove bot" (bot seat), each with a dialog to pick the type or confirm.
- **The bot's empire page (UC-007):** its reports and order sheets, like any player's.

| Page | Access |
|------|--------|
| Game set-up (`/games/{gameNumber}/setup`) | Game master of the game (the admin reads only) |
| Game page, empires table (`/games/{gameNumber}/admin`) | Game master of the game (the admin reads only) |
| Bot's empire (`/games/{gameNumber}/admin/empires/{player}`) | Game master of the game (the admin reads only) |

---

## Implementation Decisions

- **Data model:** `empire.bot_type` holds the bot type's key and is NULL for a person's seat. A bot seat has no `user_id`; V1 checks that a seat never has both.
- **Same code as a player (BR-03):** while a bot plays, the order sheet and the turn report resolve the bot's own empire instead of a logged-in user, so every order runs the player's checks. People's requests never set this, so nothing changed for them. A bot reads its latest report, up to 10 earlier ones and its order sheet.
- **Rulebook knowledge (BR-02):** besides its reports, a bot knows the planet table and the distances of the galaxy map. Every player knows them from the rules; they describe the start of a game, not the game as it is now.
- **Bot types (BR-07):** Balanced, Conqueror and Builder share one way of playing with different settings: how large an attack margin, how many ships stay home, how much is spent on ships, when to start a war, and what spare PP go into. They grow their economy, take neutral planets nearby from the first turn, gather idle ships at the planet closest to the front, ally with everyone else, answer friendly and hostile messages, and later go to war with a weak neighbour. They never spend PP or declare war in a way that could make their PP negative (UC-017 BR-07). They keep every planet's PDU at least at its home defence, so that no planet revolts (UC-021 step 6): the PDU missing up to it, which on a newly conquered planet is all of them, are built first, as far as the workforce goes, and only the PDU above it are limited to 40 % of the workforce.
- **When bots play (BR-10):** on one background thread, one after another, once the change that opened the turn is committed. That change is the game's start, an evaluation, a seat given to a bot, or a changed bot type. After a restart, bots without submitted orders catch up. The time limit is `aoe.bots.time-limit`, 120 seconds by default.
- **News:** AF-1 publishes the same news as a stand-by player's takeover. AF-2 publishes "<ruler> has been removed after 2 turns without orders. A new ruler has taken over the empire." AF-3 publishes "<ruler> has left the game. The empire waits for a new ruler." None of them mention a bot (BR-05).
- **What the game master sees (BR-05):** the game page and the turn page show "Bot · <type>" where a player's name would be. In a bot empire's report (UC-007), its press and messages are signed "(bot)".
- **Set-up page:** "Add bot" adds a seat with a type select, and each bot seat has "Remove". Without bots, the counts read as in UC-011.
- **Game page:** the actions column has a fixed width, so a seat with two actions stacks them instead of pushing the table wider.
- **Tests:** `UC034GmAssignBots` covers the main flow, AF-1 to AF-7 and the business rules. A probe bot type there lets each test decide what a bot does. `UC034NoBotTypes` covers AF-8.
