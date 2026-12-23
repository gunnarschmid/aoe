# UC-026: Game Master Selects the Neutral Planet Strategy

> The GM chooses how the computer-controlled neutral planets ("player 0") behave in a game. The strategies themselves are specified in [UC-027](use-case-027-system-play-neutral-planets.md).

---

**Goal:** As a game master, I want to choose a behaviour for the neutral planets of each game so that games can be more peaceful, more dangerous or more unpredictable.

**Status:** Implemented
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Game Master of the game

---

## Preconditions

- User is the game master of the game (Game.game_master_user_id).
- Game is not ENDED, and no evaluation is running.

---

## Trigger

GM picks a neutral strategy while setting up the game (UC-011 step 3), or clicks "Neutral strategy" on the game administration page.

---

## Main Flow

1. System lists the available strategies from the strategy registry, each with a short description, plus "Random". The default is CLASSIC.
2. Actor picks a strategy and confirms.
3. System stores it as Game.neutral_strategy.
4. System assigns a strategy to every currently neutral planet: the chosen one, or for "Random" a separate random draw per planet (BR-03).
5. System shows the setting. For "Random" the GM also sees the strategy drawn for each neutral planet.

---

## Alternative Flows

### AF-1: Change during a running game

**Branches from:** Main Flow step 2
**Condition:** The game is ACTIVE.

1. System warns: "The new behaviour applies from the next evaluation."
2. Continues with Main Flow step 3.
3. For "Random", System draws new assignments for all neutral planets.

### AF-2: Evaluation running

**Branches from:** Trigger
**Condition:** The current Turn is EVALUATING.

1. System disables the action until the evaluation has finished.

---

## Postconditions

- **On success:** Game.neutral_strategy is set, and every neutral planet has an assigned strategy.
- **On failure:** The previous setting is kept.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Available strategies: CLASSIC (rulebook behaviour, default), DEFENSIVE, AGGRESSIVE, CHAOTIC, and the option RANDOM. The list comes from the strategy registry, so new strategies appear without changing this use case. |
| BR-02 | The game-level setting applies to all neutral planets of the game. |
| BR-03 | RANDOM draws one concrete strategy per neutral planet, with equal probability from all registered strategies, using the seeded random source of the game. A planet keeps its drawn strategy until it is conquered or the GM changes the setting. |
| BR-04 | A planet that becomes neutral later (revolution, UC-021 step 6 / UC-022 step 10) gets the game's strategy, or a new random draw for RANDOM. |
| BR-05 | Players see the game-level setting in the game information. For RANDOM they do not see which planet drew which strategy. |
| BR-06 | Only the game's own GM can change the setting. A change takes effect at the next evaluation. |

---

## Tests

Test classes: `UC026GmSelectNeutralStrategy` (the change in a running game, the GM's list of draws, the players' view); the choice at the start in `UC011GmSetUpGame`; BR-04 for revolutions also in `UC021SystemEvaluateTurn`.

- [x] Main Flow covered (steps 1–5)
- [x] AF-1, AF-2 covered
- [x] BR-01 … BR-06 covered

Decisions where the rules are silent (2026-12-23):

- During set-up the strategy is part of the start form (UC-011); "Neutral strategy" on the game page appears once the game is ACTIVE. It is disabled, with a tooltip, while a turn is being evaluated (AF-2).
- A change rewrites the neutral planets of the last evaluated turn, which the next evaluation copies into its own turn (BR-06). Earlier turns keep their strategies.
- RANDOM after a change draws from a source seeded by the game's seed, the open turn's seed and the time of the change, so changing to Random again draws anew (AF-1 step 3). The draws at the start use the game's seed only.
- The GM's list of draws is shown below the Empires table on the game page, for RANDOM only. Players see the setting in the Overview tab of their turn report ("Neutral planets: Random").
- The strategies only differ in behaviour once UC-027 is implemented; until then they are stored and shown.

---

## UI Surface

- Strategy select (with descriptions) on the game set-up page (UC-011) and on the game administration page.
- For RANDOM: a GM-only list of neutral planets with their drawn strategy.
- Game information for players: "Neutral planets: (strategy)".

| Page | Access |
|------|--------|
| Game administration – Neutral strategy (`/games/{gameNumber}/admin`, dialog) | Game master of the game (the admin reads only) |
| Game information (turn report Overview tab, `/games/{gameNumber}/report/{turn}`) | Authenticated players of the game |
