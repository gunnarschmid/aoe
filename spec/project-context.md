# Project Context

> High-level context for the project: the problem being solved, who it's for, what's in scope, and what constraints apply.

## 1. Vision

The Ashes of Empire Evaluation System is a web application that manages game sessions for the tabletop game "The Ashes of Empire" (originally by Mike Costello and Harald Topf). It enables game masters to run multiple games and allows players to view their turn reports and submit their orders from both a web interface and via REST API (supporting future mobile apps). The system serves as the single source of truth for all game data and turn progression.

## 2. Users

- **Game Master (GM):** An authenticated user with elevated permissions who can start and end games, set turn deadlines, run turn evaluations, view all player data, and manage the overall game progression.
- **Player:** An authenticated user who can view only their own game data, submit their orders for the next turn, and monitor the game state within their games.
- **Visitor:** Someone who is not logged in. A visitor can see the start page, log in, create a player account while an admin has opened registration (UC-028), and reset a forgotten password (UC-030). Visitors never see game data.
- **Mobile/External App:** A client consuming the REST API to access player game data and submit turns (future integration point).

## 3. Constraints

- All data and business logic runs within the application itself; there are no integrations with other applications or third-party services.
- The application depends on two external servers: a **MariaDB database** for all data (see `architecture.md`, section 5) and an **SMTP mail server** for account emails, confirming a sign-up (UC-028) and resetting a password (UC-030).
- Game rules will be provided in a separate document and may be integrated into the application at a later phase.
- Authentication and authorization are required for everything except a small set of public pages: the start page, login, sign-up with email confirmation, and password reset. All game data requires login.
- The application must support concurrent games.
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
