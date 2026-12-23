# Project Context

> High-level context for the project: the problem being solved, who it's for, what's in scope, and what constraints apply.

## 1. Vision

The Ashes of Empire Evaluation System is a web application that manages game sessions for the tabletop game "The Ashes of Empire" (originally by Mike Costello and Harald Topf). It enables game masters to run multiple games and allows players to view their turn reports and submit their orders from both a web interface and via REST API (supporting future mobile apps). The system serves as the single source of truth for all game data and turn progression.

## 2. Users

- **Admin:** The one administrator account of an installation, created from environment variables at startup (UC-029). Only the admin can create new games and assign their game master, disable, re-enable and delete user accounts, and open or close registration. The admin does not play and does not run games; a person who wants to do that as well uses a second, ordinary account.
- **User:** Anyone with an ordinary account. Whether a user is a game master or a player is decided per game, not by the account: the same user can run one game and play in another.
- **Game Master (GM):** The user the admin has assigned to run one particular game. Each game has exactly one game master, whom the admin can replace. The game master sets up the game (players, home planets, neutral strategy), starts and ends it, sets turn deadlines and the rhythm between turns, decides on early evaluation (turn evaluations start by themselves at the deadline, or early once all orders are in; the game master can also start one by hand), sees all player data of that game, and manages its progression. A game master has no rights in other games.
- **Player:** A user who holds an empire in a game. A player sees only their own data of that game, submits orders for the next turn, and follows the game state. In any one game a user is either its game master or a player, never both.
- **Visitor:** Someone who is not logged in. A visitor can see the start page, log in, create an account while the admin has opened registration (UC-028), and reset a forgotten password (UC-030). Visitors never see game data.
- **Mobile/External App:** A client consuming the REST API to access player game data and submit turns (future integration point).

## 3. Constraints

- All data and business logic runs within the application itself; there are no integrations with other applications or third-party services.
- The application depends on two external servers: a **MariaDB database** for all data (see `architecture.md`, section 5) and an **SMTP mail server** for account emails, confirming a sign-up (UC-028) and resetting a password (UC-030).
- Game rules will be provided in a separate document and may be integrated into the application at a later phase.
- Authentication and authorization are required for everything except a small set of public pages: the start page, login, sign-up with email confirmation, and password reset. All game data requires login.
- The application must support concurrent games.
- Access to game data depends on the user's part in that game (game master or player), not on an account-wide role. Only the admin's rights are account-wide.
- Game history is never changed after the fact. Accounts that have taken part in a game are therefore not deleted but anonymized: their personal data is removed and their empire stays in the history as a former player. Only accounts that never took part in a game are deleted completely.
- Both Web UI and REST API must expose the same core functionality.
- Out of scope: the postal-play money system of the rulebook (§1.4, §1.5): player money accounts, turn fees, bonuses on credit, withholding reports for unpaid fees, refunds, and postage for express messages. Playing is free of charge; a paid model would be a new use case.

> For technology stack and application structure details, see [`architecture.md`](architecture.md).

---

# Related Documents

- [Spec README](README.md) — process overview and workflow
- [Architecture](architecture.md) — technology stack and application structure
- [Design System](design-system.md) — theme, component usage, and visual standards
- [Use Case Template](use-cases/use-case-template.md) — template for feature specifications
- [Data Model](datamodel/datamodel.md) — entity definitions and relationships
