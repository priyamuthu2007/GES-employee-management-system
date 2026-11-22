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

Database changes are managed by Flyway. Hibernate validates the schema on startup. PostgreSQL data and uploads use separate Docker volumes. Uploaded files are stored under a non-public storage directory, with UUID-based names and metadata in PostgreSQL; downloads pass through authenticated API endpoints.

## Access model

- `SUPER_ADMIN`: full employee access, user administration, document authorization and retention-safe employee/document deactivation.
- `HR_ADMIN`: employee and qualification management, document upload/replacement/verification, reporting and search.
- `VIEWER`: employee search and profile/document metadata. File downloads require explicit authorization by an administrator.

The application does not seed sample employees or hard-code dashboard values. It starts with an empty directory; add real employee records after signing in.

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
