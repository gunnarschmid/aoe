# Ashes of Empire Evaluation System

A web application for running games of the turn-based play-by-mail strategy game "The Ashes of Empire". Game masters set up and run games; players read their turn reports and give their orders in the browser; the system evaluates every turn at its deadline.

- **Players** see their empire's turn reports (planets, fleets, combat, intelligence, Galactic Media), give orders for the next turn and send press and secret messages.
- **Game masters** fill a game from the waiting list, set deadlines and the rhythm between turns, review press, choose how neutral planets behave, hand seats to stand-by players and end games.
- **The admin** creates games, assigns their game master, manages accounts and opens or closes registration.
- **Everyone logged in** sees the Hall of Fame and the final standings of ended games.

Built with Java 25, Spring Boot 4, Vaadin 25 (Flow) and Flyway. H2 for development and tests, MariaDB in production.

## Requirements

- **JDK 25.** Nothing else: the Maven wrapper (`./mvnw`) downloads Maven, and Vaadin downloads Node.js on the first build.
- For production: a **MariaDB** database and an **SMTP** server. Docker is optional.

## Quick Start

```bash
git clone https://github.com/gunnarschmid/aoe.git
cd aoe
./mvnw -Dspring-boot.run.profiles=dev
```

The first start takes a few minutes while the frontend is built. Then open http://localhost:8080.

- The `dev` profile fills the empty development database with test data: 28 users, two running games, an ended one and one in set-up. Every test user has the password `test-pass`, e.g. `Alpha` (a player), `Hydra` (a game master) or `Xray` (a stand-by player with a seat offer).
- The admin is `admin` / `admin`.
- Emails, such as confirmation and password reset links, are written to the log; no mail server is needed.
- The development database lives in `./data/`. Delete the folder to start over.

Without `-Dspring-boot.run.profiles=dev`, `./mvnw` starts on an empty database with only the admin account.

[DEVELOPMENT.md](DEVELOPMENT.md) lists all test users and what they are set up for.

## Tests

```bash
./mvnw test                                   # all tests
./mvnw test -Dtest=UC021SystemEvaluateTurn    # one test class
```

Tests use an in-memory H2 database and need no external services. Each use case has its own test class under `src/test/java/com/nassoman/aoe/usecases/`.

## Production

Build the image and run it with the `prod` profile, which the image sets:

```bash
docker build -t aoe:latest .
docker run -p 8080:8080 --env-file aoe.env aoe:latest
```

Or build a JAR with `./mvnw clean package` and run `java -jar target/*.jar --spring.profiles.active=prod`.

The configuration comes from environment variables only:

| Variable | Purpose |
|----------|---------|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MariaDB connection, e.g. `jdbc:mariadb://db:3306/aoe` |
| `AOE_ADMIN_USERNAME`, `AOE_ADMIN_EMAIL`, `AOE_ADMIN_PASSWORD` | The admin account, created on the first start; remove the password afterwards |
| `AOE_BASE_URL` | The public address, used for links in emails |
| `MAIL_FROM`, `MAIL_HOST` | Sender and SMTP server; `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH` and `MAIL_STARTTLS` are optional |
| `PORT`, `SESSION_TIMEOUT` | Optional: HTTP port (default 8080) and session timeout after the last tab closes (default 30 minutes) |

Create the database with UTF-8:

```sql
CREATE DATABASE aoe CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

Flyway creates the schema on the first start. Registration is closed on a new installation; the admin opens it under Settings. [DEVELOPMENT.md](DEVELOPMENT.md) has the details on each setting.

## How the Project Is Built

The application is developed spec-first: `spec/` describes it, and the code follows from it.

| Path | Contents |
|------|----------|
| `spec/project-context.md` | Vision, users, scope and constraints |
| `spec/architecture.md` | Technology stack and application structure |
| `spec/datamodel/` | Entities, relationships and the galaxy's reference data |
| `spec/use-cases/` | One file per feature, with its flows, business rules and UI |
| `spec/design-system.md` | Theme and visual standards |
| `.claude/skills/` | The AI workflow used to implement use cases: code, tests, visual check, commit |

Every use case marked Implemented has a matching test class. See [`spec/README.md`](spec/README.md) for the workflow.

## License

Public domain under the [Unlicense](LICENSE.md).
