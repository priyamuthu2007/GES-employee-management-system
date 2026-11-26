# EmployeeHub

EmployeeHub is a React/Vite employee directory and Spring Boot REST API backed by PostgreSQL. It includes JWT authentication, role-protected employee and user administration, paginated case-insensitive search, dynamic dashboard statistics, multi-qualification profiles, and private employee document storage.

## Run with Docker Compose

1. Copy `.env.example` to `.env`.
2. Set unique passwords for `DATABASE_ADMIN_PASSWORD`, `DATABASE_MIGRATION_PASSWORD`, and `DATABASE_RUNTIME_PASSWORD`. Generate a base64-encoded JWT signing key with at least 32 random bytes (for example, `openssl rand -base64 32`).
3. Start the services with `docker compose up --build`.
4. Open `http://localhost` and sign in with `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD`.

The bootstrap user is created only when both bootstrap variables are set and no user with that email exists. The API refuses a bootstrap password shorter than 12 characters. Do not commit `.env`.

Compose initializes three distinct PostgreSQL identities: `employeehub_admin` (database initialization/administration only), `employeehub_migrator` (Flyway migrations and ownership of migrated objects), and `employeehub_app` (application DML only; no database/schema ownership or DDL privileges). The admin password is not passed to the API. The API receives the runtime credential for its datasource and the migration credential for Flyway. Flyway applies `afterMigrate.sql` to grant application-table and sequence access while removing access to `flyway_schema_history`.

The role initialization script is run by the official PostgreSQL image only when `employeehub_database` is initialized as a new volume. Changing `POSTGRES_USER` or adding the script does not update an existing volume. **Do not remove or recreate an existing volume.** For an existing isolated database, an administrator must review and run `backend/src/main/resources/db/role-bootstrap/for-existing-test-database.sql` against that explicitly identified database, then verify table/sequence ownership and grants. The script acts on the database to which `psql` is connected and reads migration/runtime passwords from `DATABASE_MIGRATION_PASSWORD` and `DATABASE_RUNTIME_PASSWORD`; verify the database name before running it. Plan a controlled role transition and backup for any non-test deployment; do not point that script at development or production without a separately approved change.

## Local development

- Database: PostgreSQL 16+, database/user `employeehub`.
- API: Java 21 and Maven; run from `backend` with `mvn spring-boot:run`.
- UI: Node.js 20+; run from `frontend` with `npm install` and `npm run dev`.
- Native local development can continue to use `DATABASE_URL`, `DATABASE_USER`, and `DATABASE_PASSWORD` for its development database. This local convenience is not the production privilege model. Set `VITE_API_URL` if the API is not proxied at `/api`.
- Replaced document files are referenced in PostgreSQL and retained for `DOCUMENT_RETENTION_DAYS` (default `90`). Cleanup is scheduled daily at 03:15 by default, but is disabled until `DOCUMENT_CLEANUP_ENABLED=true`. Set `DATABASE_BACKUP_RETENTION_DAYS` to the longest database backup recovery window; the API refuses to start if document retention is shorter. Keep file-storage backups at least as long as database backups, and approve retention with company policy before enabling cleanup.
- To validate PostgreSQL migrations without using the development database, select and explicitly verify an isolated test database before connecting. Run with `SPRING_PROFILES_ACTIVE=postgres-test`, `TEST_DATABASE_URL`, `TEST_DATABASE_USER`, and `TEST_DATABASE_PASSWORD` for the restricted application datasource, plus `MIGRATION_DATABASE_URL`, `MIGRATION_DATABASE_USER`, and `MIGRATION_DATABASE_PASSWORD` for Flyway. The two URLs must point to the same isolated database and the usernames must be distinct. This profile fixes Hibernate to schema validation, enables Flyway, uses a separate test upload path, and keeps automatic cleanup disabled. Do not use `employeehub_security_test_20261126` or `employeehub_security_restore_test` unless the target is explicitly confirmed for the current test.
- When running Maven from `backend`, the API imports the optional `../.env` file. Environment variables still take precedence. Docker Compose passes only explicitly selected variables to the API; the PostgreSQL admin password is not included.
- For production, activate `SPRING_PROFILES_ACTIVE=prod`. The production profile does not import the local `.env` file and requires explicit runtime `DATABASE_URL` (PostgreSQL JDBC URL using `sslmode=verify-full`), `DATABASE_USER`, `DATABASE_PASSWORD`, separate `MIGRATION_DATABASE_URL` (same database with TLS hostname verification), `MIGRATION_DATABASE_USER`, `MIGRATION_DATABASE_PASSWORD`, `JWT_SECRET` (Base64 for at least 32 random bytes), `CORS_ALLOWED_ORIGIN` (HTTPS origin), and `STORAGE_LOCATION` (absolute private path). Runtime and migration usernames and passwords must differ. Supply secrets through the deployment platform's approved secret mechanism; do not commit them. Startup validation checks these requirements without printing their values.

### Exact Windows commands

```powershell
# PostgreSQL 17.12 installed by the Windows installer is often not on PATH.
$env:Path += ";C:\Program Files\PostgreSQL\17\bin"

# Repository root
Copy-Item .env.example .env
openssl rand -base64 32
# Paste the generated value into JWT_SECRET in .env, and set the remaining secrets.

# Docker deployment
docker compose up --build

# Native local-development PostgreSQL setup only (run once)
psql -U postgres -c "CREATE USER employeehub WITH PASSWORD 'replace-with-a-strong-password';"
psql -U postgres -c "CREATE DATABASE employeehub OWNER employeehub;"

# Backend
Set-Location backend
$env:DATABASE_URL='jdbc:postgresql://localhost:5432/employeehub'
$env:DATABASE_USER='employeehub'
$env:DATABASE_PASSWORD='replace-with-a-strong-password'
$env:JWT_SECRET='paste-a-base64-key-with-at-least-32-random-bytes'
$env:BOOTSTRAP_ADMIN_EMAIL='admin@your-company.example'
$env:BOOTSTRAP_ADMIN_PASSWORD='replace-with-a-unique-password-at-least-12-characters'
mvn spring-boot:run

# Frontend in a second terminal
Set-Location ../frontend
npm install
npm run dev
```

Use Maven 3.9+ if `mvn` is not already on PATH. The API runs at `http://localhost:8080`; the Vite UI runs at `http://localhost:5173`.

Verify migrations and startup:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
psql "postgresql://employeehub:<password>@localhost:5432/employeehub" -c "\dt"
psql "postgresql://employeehub:<password>@localhost:5432/employeehub" -c "SELECT COUNT(*) FROM employees;"
```

Database changes are managed by Flyway. Hibernate validates the schema on startup. PostgreSQL data and uploads use separate Docker volumes. Uploaded files are stored under a non-public storage directory, with UUID-based names and metadata in PostgreSQL; downloads pass through authenticated API endpoints.

The native SQL setup above is for local development only. In Compose, the initialization account owns the database; the migration account receives `CONNECT`, `USAGE` and `CREATE` on the application schema and owns migration-created objects; the runtime account receives `CONNECT`, schema `USAGE`, `SELECT`/`INSERT`/`UPDATE` on application tables (activity is read/insert only), and `USAGE`/`SELECT` on application sequences. Runtime receives no database ownership, schema `CREATE`, table/sequence ownership, role-management, delete, or Flyway-history privileges. These grants are provisioned on a fresh Compose volume and by the guarded admin bootstrap procedure for a previously initialized isolated database. Existing production grants are not changed automatically.

## Access model

- `SUPER_ADMIN`: full employee access, user administration, document authorization and retention-safe employee/document deactivation.
- `HR_ADMIN`: employee and qualification management, document upload/replacement/verification, reporting and search.
- `VIEWER`: organization-wide employee search and profiles with backend redaction of phone, date of birth, gender, address, emergency-contact details, previous-experience narratives, employment-history notes, and profile photographs. Viewers cannot access employee activity history. Dashboard certificate-expiry summaries and profile document metadata/downloads are limited to documents explicitly authorized by an administrator and marked verified.

The application does not seed sample employees or hard-code dashboard values. It starts with an empty directory; add real employee records after signing in.

## Certificate and qualification association

Add a qualification through `POST /api/employees/{employeeId}/qualifications`. When uploading a certificate through `POST /api/employees/{employeeId}/documents`, supply the optional `qualificationId` multipart/query parameter. The API rejects a qualification ID that belongs to a different employee. The employee profile API and UI return the same employee's qualification and associated certificate metadata; certificates are not shared across employee profiles.

Certificate metadata can be updated through `PUT /api/documents/{documentId}/metadata`. File bytes can be replaced through `PUT /api/documents/{documentId}/replace`. Deletion is retention-safe: SUPER_ADMIN removes the active record and preserves the stored file and audit metadata.

Replacing a certificate archives a reference to its previous storage key, actor, timestamp, and retention deadline in PostgreSQL. The scheduled cleanup checks for any active document reference before deleting an expired file, records each cleanup outcome in employee activity history, and retries failed or still-referenced files. Cleanup only touches files resolved inside the private upload directory; it never edits database backups. Cleanup is opt-in until the company has approved the retention policy and aligned file backups with database recovery.

## API outline

- `POST /api/auth/login` — email/password login; returns a short-lived JWT.
- `GET /api/dashboard` — dynamic totals, departments, recently changed employees and expiring certificates.
- `GET /api/departments` — departments with employee counts and active state; `POST|PUT /api/departments[/{id}]` — HR/SUPER_ADMIN department management; `DELETE /api/departments/{id}` deactivates without deleting, and `PUT /api/departments/{id}/activation?active=` reactivates or deactivates.
- `GET /api/employees?q=&department=&page=&size=` — searchable, department-filtered, paginated employee directory.
- `GET|POST /api/employees`, `GET|PUT|DELETE /api/employees/{id}` — employee management. Delete deactivates the record; HR/SUPER_ADMIN may also set `PUT /api/employees/{id}/activation?status=ACTIVE|INACTIVE`.
- `POST|PUT /api/employees/{id}/qualifications[/{qualificationId}]` — add or update an education qualification.
- `POST|PUT /api/employees/{id}/employment-history[/{recordId}]` — add or update a dated work-history record.
- `GET /api/employees/{id}/activity` — HR/SUPER_ADMIN-only profile activity history.
- `GET|PUT /api/employees/{id}/photo` — HR/SUPER_ADMIN-only profile photograph access and upload.
- `POST /api/employees/{id}/documents` — upload a PDF/JPG/JPEG/PNG (10 MB max).
- `GET /api/documents/{id}/download` — role-checked private file download.
- `PUT /api/documents/{id}/metadata|replace|verification`, `DELETE /api/documents/{id}` — edit details, replace, verify/authorize, or retention-safe remove a document.
- `GET /api/reports/employees.csv` — HR/SUPER_ADMIN employee CSV report.
- `GET|POST /api/admin/users` and `PUT /api/admin/users/{id}/enabled` — SUPER_ADMIN user administration.
