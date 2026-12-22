# UC-017: Player Gives Special Orders (Home Planet, Names, Political Points)

> Choose the home planet, rename ruler/empire/planets, and spend political points on spying or research. Rulebook §6.32–§6.34.

---

**Goal:** As a player, I want to set my home planet, rename things and spend political points so that I can control retreats, disguise conquests and gain intelligence or improvements.

**Status:** Pending
**Date:** 2026-12-22

---

## Actors

- **Primary actor:** Player (owner of an ACTIVE Empire)

---

## Preconditions

- Game is ACTIVE and the current Turn is OPEN.

---

## Trigger

Player opens the "Special orders" section of the order sheet.

---

## Main Flow

1. System shows the current home planet, ruler name, empire name and available PP.
2. Actor picks a new home planet from the owned planets (optional).
3. Actor enters new names for the ruler, the empire or a planet (optional).
4. Actor enters PP spending (optional): spy on planet X (7 PP), PR research on an own planet (n PP), FM% research (n PP), TM% research (n PP).
5. System shows the PP left after the spending.
6. Actor saves the draft.
7. System stores the HomePlanetOrder, RenameOrders and PoliticalPointsOrders.

---

## Alternative Flows

### AF-1: Not enough PP

**Branches from:** Main Flow step 5
**Condition:** Total spending exceeds the PP available.

1. System shows an error and blocks saving until the spending is reduced.
2. Returns to Main Flow step 4.

### AF-2: Name too long or inappropriate

**Branches from:** Main Flow step 3
**Condition:** A name is longer than 15 characters.

1. System rejects it.
2. Returns to Main Flow step 3.
3. (The GM may still reject tasteless names during evaluation, see UC-025.)

### AF-3: Pre-emptive rename of a planet not owned

**Branches from:** Main Flow step 3
**Condition:** The planet is not owned (the player plans to conquer it).

1. System accepts it with a hint: "Applies only if you conquer the planet this turn."
2. Returns to Main Flow step 4.

---

## Postconditions

- **On success:** Special orders stored in the draft.
- **On failure:** The draft is unchanged.

---

## Business Rules

| ID | Rule |
|----|------|
| BR-01 | Any owned planet can be the home planet. Losing the home planet has no effect; the system then picks another owned planet. |
| BR-02 | All retreating and fleeing fleets fly to the home planet, taking distance + 1 turn. |
| BR-03 | Names have at most 15 characters and may be changed every turn. A pre-emptive planet rename applies only if the conquest succeeds this turn, and the Galactic Media then already uses the new name. |
| BR-04 | Spying costs 7 PP and returns the planet report as it was in the previous turn. |
| BR-05 | PR research: each PP has a 50 % chance to raise the planet's PR by 0.016. |
| BR-06 | FM% / TM% research: each PP has a 50 % chance to raise FM% / TM% by 1 point (e.g. 120 → 121). Morale never goes above 150; points rolled beyond the cap are lost. |
| BR-07 | PP may become negative only through PV changes, never through spending. A negative PP total makes all of the empire's planets revolt (UC-021). |
| BR-08 | Home planet change and renames take effect at the start of evaluation, before flights. |

---

## Tests

- [ ] Main Flow covered (steps 1–7)
- [ ] AF-1, AF-2, AF-3 covered
- [ ] BR-01 … BR-08 covered

---

## UI Surface

- Special orders form: home planet select, rename fields (ruler, empire, planet + name), PP spending list with a live remaining-PP counter.

| Page | Access |
|------|--------|
| Order sheet – Special orders | Authenticated player (own empire, open turn) |
