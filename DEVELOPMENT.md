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

- **Schema changes** are Flyway migrations in `src/main/resources/db/migration` (`V<n>__<description>.sql`), written in SQL that runs on both MariaDB and H2. Hibernate only validates the schema. Never edit a migration that has been applied; add a new one.
- **Galaxy data** (`V2__galaxy_data.sql`) is generated from `spec/datamodel/galaxy/*.csv`:

  ```bash
  python3 scripts/generate-galaxy-migration.py spec/datamodel/galaxy src/main/resources/db/migration/V2__galaxy_data.sql
  ```
