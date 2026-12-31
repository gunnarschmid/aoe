# Flyway migrations

Versioned schema migrations (`V<n>__<description>.sql`), applied on startup.
The same scripts run on MariaDB (production) and H2 in MariaDB mode (development and tests),
so use portable SQL only. See `spec/architecture.md`, section 5.

- `V1__schema.sql`: the whole schema.
- `V2__galaxy_data.sql`: the galaxy reference data, generated from `spec/datamodel/galaxy/*.csv`
  by `scripts/generate-galaxy-migration.py`; do not edit by hand.
- `V3__longer_names.sql`: ruler, empire and planet names of up to 30 characters (UC-017 BR-03).
- `V4__combat_outcome.sql`: what became of the planet in a combat (UC-022 BR-08).
- `V5__languages.sql`: the account's language and translatable system news (UC-036).
- `V6__email_change.sql`: pending changes of an account's email address (UC-037).

## Frozen from the first deployment on

Until the application is deployed for the first time, the migrations may still be edited or
merged, as long as no database has to be kept: after such a change, delete the development
database (`./data/`) so it is rebuilt, and recreate any other database. A deleted migration
stays in `target/classes/db/migration` until `./mvnw clean` (or until you delete it there),
and Flyway would still apply it.

From the first deployment on, every migration that has been applied is **frozen**:
never edit, rename, merge or delete it, because Flyway rejects a changed checksum and
deployed databases cannot be rebuilt. Every schema change is then a new migration
(`V3__…`, `V4__…`), and existing rows are converted in that migration.
