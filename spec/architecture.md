# Architecture

> Technology stack and application structure. `pom.xml` is the source of truth for versions. Do not modify `pom.xml`, `vite.config.ts`, or `architecture.md` without asking.

---

## 1. Technology Stack

- Vaadin — server-side Java UI for admin views, client-side React for public views
- Spring Boot — auto-configuration, embedded Tomcat
- Java
- Maven (wrapper included)
- Database: **MariaDB** in production; **H2** for development and tests. All game data is stored in the database (see section 5).
- Routing: Vaadin Flow views use `@Route`. Hilla React views use file-based routing (`src/main/frontend/views/`), not `src/main/frontend/routes.tsx`.
- Testing: JUnit 5, Vaadin Browserless Tests (`browserless-test-junit6`), Vitest for React views. Tests are organized per use case, not per view — see `/use-case-tests` for the convention.

---

## 2. Application Structure

```
com.nassoman.aoe/
  Application.java              — Spring Boot entry point
  model/                        — data model: JPA entities and their enums (spec/datamodel/datamodel.md)
    common/                     — AbstractEntity (generated id, equals/hashCode)
    user/                       — AppUser, Role
    galaxy/                     — reference data: PlanetTemplate, PlanetDistance, CargoType
    waitinglist/                — WaitingListEntry, HomePlanetPreference
    game/                       — Game, GameTurn, Empire, snapshots (planets, empires, fleets, cargo), PV
    orders/                     — OrderSheet and its order rows
    vote/                       — Vote, VoteBallot
    communication/              — NewsItem (Galactic Media), SecretMessage
    report/                     — combat, spy and GNP reports, Hall of Fame
  repository/                   — Spring Data repositories, same subpackages as model
  [feature-package]/
    [FeatureView].java          — Vaadin @Route view
    [FeatureService].java       — Business logic (Spring @Service)
```

Everything that belongs to the data model (entities, their enums and embeddables) lives in `model`. Repositories live in `repository`. Only entities that are loaded on their own have a repository; child rows owned by a parent (order rows, combat participants, home-planet preferences) are saved and deleted through the parent (cascade, orphan removal). Feature packages contain views and services and use the model and repositories.

---

## 3. UIState Management

- **Signals** are the primary mechanism for managing UI state
- **Non-shared signals** for standard per-user UI state (e.g., form values, selection state, view-local data)
- **Shared signals** when state must be visible across multiple users/sessions (collaborative or real-time features) — requires **server push** to be enabled
- When using shared signals, enable push on the Application class (i.e. add a `@Push` annotation)

---

## 4. Security & Admin

- **Spring Security** with `VaadinSecurityConfigurer`
- Public routes and endpoints: `@AnonymousAllowed`
- Admin Flow routes: `@RolesAllowed("ADMIN")`
- Login: Vaadin `LoginForm` at `/login`

---

## 5. Persistence

- **All game data is stored in a relational database**: users, games, turns, snapshots, orders, reports, messages and the galaxy reference data ([data model](datamodel/datamodel.md)). There is no game state that lives only in memory or in files.
- **Databases per environment:**

  | Environment | Spring profile | Database |
  |---|---|---|
  | Production | `prod` (set by the Docker image) | MariaDB |
  | Development | default | H2, file-based (data survives restarts), MariaDB compatibility mode |
  | Tests | default / test | H2, in-memory, fresh per test run |

- **Access:** Spring Data JPA (Hibernate). Repositories per feature package as in section 2.
- **Schema:** Flyway migrations in `src/main/resources/db/migration`, the same scripts for H2 and MariaDB (portable SQL only). Hibernate only validates the schema (`spring.jpa.hibernate.ddl-auto=validate`) and never creates or changes it.
- **Reference data:** the galaxy seed data (`spec/datamodel/galaxy/*.csv`) is loaded by a Flyway migration.
- **Connection settings** for MariaDB come from environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`), never from committed files.
- **Transactions:** a turn evaluation runs in one transaction, so it is stored completely or not at all (UC-021 BR-02).

---

## 6. Coding Conventions

- **Use libraries for basic operations before writing your own helpers.** For strings, collections, numbers, I/O, dates and similar general-purpose tasks, first use what the JDK, Spring or an established library already offers. Only write custom code when none of them covers the case.
  - **Apache Commons Lang** (`commons-lang3`, already a dependency): `StringUtils`, `ObjectUtils`, `Validate`, `math.NumberUtils`, `RandomUtils`, `tuple.Pair` etc.
  - Add further Apache Commons modules when needed, e.g. `commons-text` (text formatting, escaping, similarity), `commons-collections4` (collection utilities), `commons-io` (files and streams). Prefer versions managed by Spring Boot; add other dependencies only after asking (see the note at the top).
  - Do not create general-purpose utility classes (`StringHelper`, `MyUtils`, …) that duplicate library functionality. Game-specific logic (e.g. GIP, HD, combat formulas) is domain code, not a utility, and belongs in the domain packages.
