# EmployeeHub

EmployeeHub is a React/Vite employee directory and Spring Boot REST API backed by PostgreSQL. It includes JWT authentication, role-protected employee and user administration, paginated case-insensitive search, dynamic dashboard statistics, multi-qualification profiles, and private employee document storage.

## Run with Docker Compose

1. Copy `.env.example` to `.env`.
2. Set unique database and administrator passwords. Generate a base64-encoded JWT signing key with at least 32 random bytes (for example, `openssl rand -base64 32`).
3. Start the services with `docker compose up --build`.
4. Open `http://localhost` and sign in with `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD`.

The bootstrap user is created only when both bootstrap variables are set and no user with that email exists. The API refuses a bootstrap password shorter than 12 characters. Do not commit `.env`.

## Local development

- Database: PostgreSQL 16+, database/user `employeehub`.
- API: Java 21 and Maven; run from `backend` with `mvn spring-boot:run`.
- UI: Node.js 20+; run from `frontend` with `npm install` and `npm run dev`.
- Configure `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `JWT_SECRET`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD`, and `CORS_ALLOWED_ORIGIN` for the API. Set `VITE_API_URL` if the API is not proxied at `/api`.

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

# Native PostgreSQL setup (run once)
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

## Access model

- `SUPER_ADMIN`: full employee access, user administration, document authorization and retention-safe employee/document deactivation.
- `HR_ADMIN`: employee and qualification management, document upload/replacement/verification, reporting and search.
- `VIEWER`: employee search and profile/document metadata. File downloads require explicit authorization by an administrator.

The application does not seed sample employees or hard-code dashboard values. It starts with an empty directory; add real employee records after signing in.

## Certificate and qualification association

Add a qualification through `POST /api/employees/{employeeId}/qualifications`. When uploading a certificate through `POST /api/employees/{employeeId}/documents`, supply the optional `qualificationId` multipart/query parameter. The API rejects a qualification ID that belongs to a different employee. The employee profile API and UI return the same employee's qualification and associated certificate metadata; certificates are not shared across employee profiles.

Certificate metadata can be updated through `PUT /api/documents/{documentId}/metadata`. File bytes can be replaced through `PUT /api/documents/{documentId}/replace`. Deletion is retention-safe: SUPER_ADMIN removes the active record and preserves the stored file and audit metadata.

## API outline

- `POST /api/auth/login` — email/password login; returns a short-lived JWT.
- `GET /api/dashboard` — dynamic totals, departments, recently changed employees and expiring certificates.
- `GET /api/employees?q=&page=&size=` — searchable, paginated employee directory.
- `GET|POST /api/employees`, `GET|PUT|DELETE /api/employees/{id}` — employee management. Delete deactivates the record.
- `POST /api/employees/{id}/qualifications` — add an education qualification.
- `POST /api/employees/{id}/employment-history` — append a dated work-history record.
- `GET /api/employees/{id}/activity` — profile activity history.
- `PUT /api/employees/{id}/photo` — upload a private JPG/JPEG/PNG profile photograph.
- `POST /api/employees/{id}/documents` — upload a PDF/JPG/JPEG/PNG (10 MB max).
- `GET /api/documents/{id}/download` — role-checked private file download.
- `PUT /api/documents/{id}/replace|verification`, `DELETE /api/documents/{id}` — replace, verify/authorize, or retention-safe remove a document.
- `GET /api/reports/employees.csv` — HR/SUPER_ADMIN employee CSV report.
- `GET|POST /api/admin/users` and `PUT /api/admin/users/{id}/enabled` — SUPER_ADMIN user administration.
