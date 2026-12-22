# Flyway migrations

Versioned schema migrations (`V<n>__<description>.sql`), applied on startup.
The same scripts run on MariaDB (production) and H2 in MariaDB mode (development and tests),
so use portable SQL only. See `spec/architecture.md`, section 5.
