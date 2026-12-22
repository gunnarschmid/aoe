# Development

## Build & Run Commands

```bash
./mvnw                            # Run in dev mode (default goal: spring-boot:run)
./mvnw clean package              # Production build (JAR in target/)
./mvnw test                       # Run all tests
./mvnw test -Dtest=ClassName      # Run a single test class
```

The app runs on port 8080 (configurable via `PORT` env var).

## Docker

To build a Docker image, run:

```bash
docker build -t my-application:latest .
```

If you use commercial components, pass the license key as a build secret:

```bash
docker build --secret id=proKey,src=$HOME/.vaadin/proKey .
```

## Database

See `spec/architecture.md`, section 5.

- **Development** (default profile): file-based H2 in `./data/` (git-ignored). Delete the folder to start from an empty database.
- **Tests:** in-memory H2, configured in `src/test/resources/config/application.properties`.
- **Production** (`prod` profile, set by the Docker image): MariaDB. Set these environment variables:

  ```bash
  DB_URL=jdbc:mariadb://<host>:3306/<database>
  DB_USERNAME=<user>
  DB_PASSWORD=<password>
  ```

- **MariaDB database** must use UTF-8 for names and messages:

  ```sql
  CREATE DATABASE aoe CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
  ```

- **Schema changes** are Flyway migrations in `src/main/resources/db/migration` (`V<n>__<description>.sql`), written in SQL that runs on both MariaDB and H2. Hibernate only validates the schema. Until the first deployment, migrations may still be changed (see `src/main/resources/db/migration/README.md`); then delete `./data/` so the development database is rebuilt. From the first deployment on, never edit a migration; add a new one.
- **Galaxy data** (`V2__galaxy_data.sql`) is generated from `spec/datamodel/galaxy/*.csv`:

  ```bash
  python3 scripts/generate-galaxy-migration.py spec/datamodel/galaxy src/main/resources/db/migration/V2__galaxy_data.sql
  ```

## Admin Account

See UC-029 (`spec/use-cases/use-case-029-system-create-initial-admin.md`).

- **Development:** on an empty database the app creates the account `admin` with password `admin`. Delete `./data/` to get it again.
- **Production:** set these environment variables for the first start. The app creates the admin while no admin exists, and ignores the variables afterwards; remove `AOE_ADMIN_PASSWORD` once the account exists.

  ```bash
  AOE_ADMIN_USERNAME=<3–20 characters: letters, digits, - and _>
  AOE_ADMIN_EMAIL=<email address>
  AOE_ADMIN_PASSWORD=<at least 10 characters>
  ```

  Incomplete or invalid values stop the startup with an error that names the variable. The development admin is never created in production or on MariaDB.

## Registration and Email

See UC-028 (`spec/use-cases/use-case-028-visitor-register-account.md`).

- **Registration is closed** on a new installation. An admin opens it on `/admin/settings`.
- **Development:** no mail server is needed. Emails, including the confirmation link, are written to the log.
- **Production:** set these environment variables:

  ```bash
  AOE_BASE_URL=https://<host>          # used to build the link in the confirmation email
  MAIL_FROM="Ashes of Empire <noreply@<host>>"
  MAIL_HOST=<smtp host>
  MAIL_PORT=587                         # optional, default 587
  MAIL_USERNAME=<user>                  # optional
  MAIL_PASSWORD=<password>              # optional
  MAIL_SMTP_AUTH=true                   # optional, default true
  MAIL_STARTTLS=true                    # optional, default true
  ```

- **Password reset** (UC-030): "Forgot password?" on the login page. In development the reset link is written to the log like all emails; it is valid for 1 hour.
- **Cleanup:** every day at 03:30 UTC the app deletes player accounts whose email was not confirmed within 7 days.

## Sessions

See UC-001 (`spec/use-cases/use-case-001-player-login.md`), BR-03.

- A session stays alive while a browser tab is open and ends 30 minutes after the last tab was closed. Set `SESSION_TIMEOUT` (e.g. `2h`) to change the 30 minutes.
