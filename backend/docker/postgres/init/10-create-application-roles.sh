#!/usr/bin/env bash
set -Eeuo pipefail

: "${POSTGRES_DB:?POSTGRES_DB is required}"
: "${DATABASE_MIGRATION_PASSWORD:?DATABASE_MIGRATION_PASSWORD is required}"
: "${DATABASE_RUNTIME_PASSWORD:?DATABASE_RUNTIME_PASSWORD is required}"

psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --set ON_ERROR_STOP=1 <<'SQL'
\getenv migration_password DATABASE_MIGRATION_PASSWORD
\getenv runtime_password DATABASE_RUNTIME_PASSWORD
SELECT current_database() AS database_name \gset

CREATE ROLE employeehub_migrator LOGIN PASSWORD :'migration_password';
CREATE ROLE employeehub_app LOGIN PASSWORD :'runtime_password';

GRANT CONNECT ON DATABASE :"database_name" TO employeehub_migrator, employeehub_app;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO employeehub_migrator;
GRANT USAGE ON SCHEMA public TO employeehub_app;
SQL
