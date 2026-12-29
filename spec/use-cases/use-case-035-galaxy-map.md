# UC-035: Player Views the Galaxy Map

---

**Goal:** As a player, I want to see a map of the galaxy that shows everything my turn reports have told me so far, i.e. who owns which planet and which fleets I know of, so that I can plan my orders at a glance.

**Status:** Pending (travel times added 2026-12-29: steps 11–16 and BR-10 … BR-13; the rest is implemented, BR-09 waits for UC-008)
**Date:** 2026-12-29

> A use case cannot be marked as **Implemented** unless all criteria in the use-case implementation workflow are fulfilled.

---

## Actors

- **Primary actor:** Player (holds an Empire in the game)
- **Secondary actors:** Game master of the game, who opens the map of the whole galaxy or the map as one player sees it (AF-6)

---

## Preconditions

- The user is logged in.
- The user is a player or the game master of the game.
- At least turn 0 has been evaluated, i.e. the game has been started (UC-002).

---

## Trigger

The player opens the "Map" tab of the turn report (UC-012), or the game master opens the galaxy map from their game page.

---

## Main Flow

1. Player opens the "Map" tab of the turn report for turn T (the latest evaluated turn, or the one chosen in the turn selector).
2. System draws the galaxy on a blank canvas, fitted to the page width, with all 40 planets at their map positions, each labelled with its number and its last known name (BR-03, BR-06).
3. System colours every planet by its last known owner: one fixed colour per player number, grey for neutral (BR-04). A planet whose owner was not seen in turn T is drawn in a paler version of that colour (BR-02). A legend lists the colour, ruler and empire name of every empire and marks the player's own empire as "you".
4. System draws the fleets known in turn T (BR-05): ships in orbit as a marker at the planet with FI/TR, ships in transit as an arrow from origin to destination labelled with FI/TR and the stage (D … D+3), and cargo shipments in transit as thin arrows in a neutral style with their cargo type and ship count.
5. Player zooms (buttons, mouse wheel, pinch), pans by dragging, or switches layers on and off: fleets in transit, fleets in orbit, cargo, planet names.
6. System redraws the map accordingly.
7. Player clicks an empire in the legend.
8. System dims all planets and fleets of the other empires, so that empire's territory stands out. Clicking it again, or clicking another empire, undoes or moves the highlight.
9. Player clicks or taps a planet.
10. System shows a panel for the planet: number, name, owner, "last seen in turn X", the values from the newest report that showed it (own planet report, spy report or combat report), the fleets known there, ships that fled from a combat there in turn T ("fled to their home planet"), and, for an own planet, a link to it in the Planets tab.
11. With a planet selected, System marks every other planet with a badge showing the travel time from the selected planet in turns, 1 to 4 (BR-10, BR-11). The empire colours stay unchanged.
12. Player picks a reach above the map: "All", "1 turn", "up to 2 turns" or "up to 3 turns".
13. System dims the planets that are farther from the selected planet than the chosen reach, so the planets within reach stand out (BR-12).
14. Player points at another planet with the mouse.
15. System draws a thin dashed line from the selected planet to it, labelled with the travel time and, on the latest turn of a running game, the arrival turn, e.g. "2 turns · arrives with turn 7" (BR-13). The line goes away when the pointer leaves the planet.
16. System lists the travel times in the planet panel, grouped by turns ("1 turn: 4 Rigel, 12 Vega … / 2 turns: …"); this is also how travel times are read on touch screens. Closing the panel removes the badges and the dimming.
17. Player picks another turn in the report's turn selector.
18. System shows the map as it was known after that turn was evaluated. Continues with step 2.

---

## Alternative Flows

### AF-1: Not allowed

**Branches from:** Main Flow step 1
**Condition:** The user has no empire in the game, or turn T is not evaluated yet, or (on the game master's map) the user is not the game's game master.

1. System shows "not found", the same as for a game number that does not exist, so nothing about the game is revealed (as UC-012 AF-2).
2. Use case ends.

### AF-2: Empire eliminated or resigned

**Branches from:** Main Flow step 1
**Condition:** The player's empire is ELIMINATED or RESIGNED.

1. System shows the "Map" tab for the turns up to the last turn the empire was active, read-only. Later turns show only the Galactic Media, as in UC-012 AF-1, and have no "Map" tab.
2. Continues with Main Flow step 2 for those turns; otherwise use case ends.

### AF-3: Game has ended

**Branches from:** Main Flow step 2
**Condition:** The game is ENDED and turn T is its final turn.

1. System shows a switch "What I knew" / "Final state" above the map, set to "Final state".
2. With "Final state", System shows the true state of the final turn: all owners, names, fleets and cargo, as the game master sees it (BR-08). With "What I knew", it shows the player's own map (BR-01).
3. Continues with Main Flow step 2. Earlier turns of an ended game always show only what was known then.

### AF-4: Planet never seen since the start

**Branches from:** Main Flow step 3
**Condition:** No report of the player up to turn T has shown the planet's owner.

1. System draws the planet with its starting owner from the rulebook (home planets and origin colonies to their players, all others neutral), in the pale style, with "last seen in turn 0".
2. Continues with Main Flow step 3.

### AF-5: Game not started yet

**Branches from:** Main Flow step 1 (game master's map)
**Condition:** The game master opens the galaxy map while turn 0 is not evaluated yet (game in SETUP).

1. System shows "The map is available once the game has started." instead of the map.
2. Use case ends.

### AF-6: Game master's view

**Branches from:** Main Flow step 1
**Condition:** The game master of the game opens the galaxy map from their game page.

1. System shows the galaxy map page with a turn selector and a view selector: "Whole galaxy" (default) and "As player 1 … 8 sees it", each with the empire's ruler name.
2. With "Whole galaxy", System shows the true state of turn T: every planet's owner and name in full colour, all fleets in orbit and in transit of every empire and of the neutral planets, and all cargo (BR-08).
3. With "As player N sees it", System shows exactly player N's map of turn T, read-only. This works for every seat, including vacant and bot seats, since their knowledge comes from the same reports.
4. Continues with Main Flow step 2 (layers, highlight and planet details work the same).

---

## Postconditions

- **On success:** The user has seen the map; nothing is stored or changed.
- **On failure:** Nothing about the game or about other empires is revealed beyond what the user may already see in their reports.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | A player's map of turn T is built only from the starting position of the rulebook (turn 0) and the player's own reports of turns 0 … T: own planets, combat reports, spy reports, ownership news in the Galactic Media (conquests, revolutions) and ally reports. Nothing else goes in; the true state of other empires is never used (except in AF-3 and for the game master). |
| BR-02 | A planet's owner counts as "last seen" in the latest turn whose report showed it; a spy report counts as turn T−1, since it shows the previous turn. Own planets are always current. A planet not seen in turn T is drawn in a paler version of its owner's colour and its details say "last seen in turn X". |
| BR-03 | A foreign planet shows the last name a report of the player showed for it; until then its starting name. Own planets show their current name. Names are as they were in turn T (UC-012 BR-07). |
| BR-04 | Every player number has one fixed colour, the same on every map and for every viewer: 8 colours that are easy to tell apart, also for colour-blind users. Neutral planets are grey. The legend names each empire by its ruler and empire name of turn T. |
| BR-05 | Fleets are drawn only for turn T itself; fleets of earlier turns are never carried over. A player's map shows: own ships in orbit and in transit; allied fleets above the reporting threshold from the ally reports (UC-012 BR-03); FI and TR in orbit of a spied planet, as of turn T−1 and marked "spied"; the ships left in orbit after a combat in turn T (the survivors of the side that held the orbit and the observers, UC-022); and cargo shipments in transit, which have no owner (UC-012 step 6). Ships that fled from a combat appear only in the planet's details. |
| BR-06 | The map is drawn entirely by the application on a blank canvas of 1000 × 722 units: no background image, no grid, nothing printed from the original map. Planets are placed at `map_x` / `map_y` of `PlanetTemplate`, and every label comes from the game data. The original map `spec/datamodel/galaxy/ashesmapgross.jpg` is only the source of these coordinates, used to cross-check them; it is never shown. The positions are for display only; distances and travel times always come from the distance table. |
| BR-07 | The map of an evaluated turn never changes, because it is derived from reports that never change (UC-012 BR-05). |
| BR-08 | For the game master, "Whole galaxy" shows the true state of turn T: all owners, names, fleets in orbit and in transit (including neutral fleets) and cargo. "As player N sees it" is exactly player N's map. |
| BR-10 | Travel times come from the distance table (`PlanetDistance`): distance D … D+3 means 1 … 4 turns (distance + 1). They are rulebook knowledge (UC-034 BR-02), so they are the same on every map, for players and the game master, in every turn and view, and reveal nothing about the game. The map positions never decide a travel time (BR-06). |
| BR-11 | A travel-time badge always shows the number of turns, so it is readable without colour. Its style gets weaker with distance: 1 turn solid dark, 2 turns solid light, 3 and 4 turns outlined. Badges use the page's text and neutral colours, never an empire colour, and do not change the planet's fill. |
| BR-12 | The reach applies only while a planet is selected; without a selection it is disabled. It dims planets and their names beyond the reach; fleets, cargo and the legend are not affected. It works together with the empire highlight (step 8): a planet is dimmed if either one dims it. The chosen reach stays when another planet is selected. |
| BR-13 | The arrival turn is the one a flight ordered now would arrive with (UC-014 step 3): for the latest evaluated turn T of a running game, orders are for turn T+1, so a planet at distance d arrives with turn T+1+d. On earlier turns, ended games and the game master's map, only the travel time is shown. |
| BR-09 | The REST API offers the map data of the player's empire as `GET /api/games/{gameId}/turns/{turnNumber}/map` (`latest` allowed): every planet with known owner, name and last-seen turn, and the known fleets and cargo, by the same rules. The drawn map is part of the web UI only. This endpoint is built together with UC-008 (on hold). |

---

## Tests

> Tests verify the flows and business rules above. There is no separate acceptance-criteria list — the flows and rules *are* the acceptance criteria. The use case's test class, folder, and naming conventions are defined by the `/use-case-tests` skill — do not name a test class here.

- [x] Main Flow covered (steps 1–10, 17–18)
- [ ] Main Flow covered (steps 11–16, travel times)
- [x] AF-1, AF-2, AF-3, AF-4, AF-5, AF-6 covered
- [x] BR-01, BR-02, BR-03, BR-04, BR-05, BR-06, BR-07, BR-08 covered
- [ ] BR-10, BR-11, BR-12, BR-13 covered
- [ ] BR-09 covered (once UC-008 is implemented)

---

## UI Surface

- **"Map" tab in the turn report** (`/games/N/report` for the latest turn, `/games/N/report/T` for turn T): a new tab next to the existing ones (UC-012). It uses the report's turn selector.
- **Game master's galaxy map** (`/games/N/admin/map` for the latest turn, `/games/N/admin/map/T` for turn T), linked from the game master's game page: turn selector, view selector "Whole galaxy" / "As player N sees it".
- **Canvas:** a blank area of 1000 × 722 units in the page's background colour; everything on it is drawn by the application (BR-06). It fits the page width at first and keeps its proportions. The original map `spec/datamodel/galaxy/ashesmapgross.jpg` is only a cross-check for the planet positions and is not shown.
- **Planets:** a circle in the owner's colour (paler when not seen in turn T), with the number inside and the name next to it.
- **Fleets:** a small marker beside the planet for ships in orbit (FI/TR); an arrow from origin to destination for ships in transit, labelled with FI/TR and the stage; thin neutral arrows for cargo. Spied orbits are marked "spied".
- **Controls:** zoom in/out buttons, mouse wheel and pinch zoom, drag to pan, "fit to width"; checkboxes for the layers fleets in transit, fleets in orbit, cargo and planet names; a legend with a colour swatch, ruler and empire name per empire (own empire marked "you", click to highlight); on the final turn of an ended game the switch "What I knew" / "Final state" (AF-3).
- **Planet panel:** opens on click or tap, next to the map on wide screens and below it on small ones; closes with a close button or a click on empty space. It ends with the section "Travel times", grouped by turns (step 16).
- **Travel times:** with a planet selected, a small numbered badge (1–4) beside every other planet (BR-11); the selected planet keeps its selection ring. Above the map, next to the layer switches, the reach control "All · 1 turn · up to 2 · up to 3" (BR-12). Pointing at a planet draws a dashed line with the travel time and arrival turn (BR-13). The 780 planet pairs are never all drawn at once.
- Colours follow the design system: the 8 empire colours and the neutral grey are defined once and used for map, legend and any other place that shows empires.

| Page | Access |
|------|--------|
| Map tab in the turn report | Authenticated: player with an empire in the game; everyone else "not found" (AF-1) |
| Game master's galaxy map | Authenticated: the game's game master; everyone else "not found" (AF-1) |
