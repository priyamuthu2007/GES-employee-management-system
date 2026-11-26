# EmployeeHub Production Security Remediation Plan

**Phase:** Production Readiness Phase 1 — assessment and planning  
**Status:** Read-only plan; no remediation or deployment is authorized  
**Prepared:** 2026-11-26  
**Scope:** Existing EmployeeHub backend, frontend, Docker Compose, and deployment documentation

This plan is based on current repository source/configuration review. Findings about configured source behavior are distinguished from assumptions about a production environment, which was not available for verification. No databases, live services, secrets, or real employee records were accessed. No tests were run for this assessment.

## Executive summary

EmployeeHub has useful security controls in place: BCrypt password hashing, signed expiring JWTs, database-backed account/role checks on requests, backend role guards, field redaction for Viewers, explicit document authorization, and private UUID-based file storage with path normalization and basic content signature checks.

The highest-priority items before production use are:

1. **Separate database initialization/admin, migration, and runtime identities.** The checked-in Compose file configures the official PostgreSQL container’s `POSTGRES_USER` and the API’s `DATABASE_USER` as the same `employeehub` identity. The official image initializes `POSTGRES_USER` as a superuser, so this is a verified configuration risk for deployments using this Compose initialization path.
2. **Require HTTPS at the public edge.** The included Nginx configuration and Compose publication are HTTP-only. If there is no independently configured TLS terminator, login credentials and bearer tokens can be intercepted in transit.
3. **Add login throttling and decide MFA/session revocation policy.** No login throttling or lockout was found. Logout is client-side token removal only; copied tokens remain usable until expiry.
4. **Use production-safe error responses and establish production secret delivery.** The base configuration includes exception messages; the repository does not establish a production secrets manager or production-specific profile.

These are recommendations, not completed fixes. Resolve and test them before using real employee data. Provider-specific HTTPS, network, secrets, and database controls depend on the selected hosting environment.

## 1. Verified findings

### 1.1 High-priority verified configuration risk — database role reuse

- **Severity:** High priority / material security misconfiguration.
- **Evidence:** [docker-compose.yml](./docker-compose.yml) sets `POSTGRES_USER: employeehub` for the official PostgreSQL image and sets `DATABASE_USER: employeehub` for the API.
- **Impact:** Under the official image initialization convention, the configured initialization user is a PostgreSQL superuser. If deployed as written with a newly initialized volume, application runtime connections therefore have broader database privileges than needed. An application compromise could have database-administration impact.
- **Scope qualification:** This is a risk in the checked-in Compose configuration, not a verification of any running database or previously initialized volume. Existing databases and roles may differ.
- **Recommended fix:** Separate identities:
  - Database bootstrap/administration identity, used only for provisioning and tightly controlled administration.
  - Flyway migration identity, with only required schema DDL and migration-history access.
  - Application runtime identity, limited to required application DML/sequence privileges and explicitly without role creation, database creation, or schema alteration.
- **Migration viability:** Flyway is a project dependency and migrations V1–V5 exist, but the current configuration does not show separate Flyway credentials. Flyway will need a dedicated credential path/property separate from Spring’s application datasource. Whether all migrations run with a narrowly scoped migration role has **not** been verified and needs an isolated PostgreSQL integration test. Do not remove schema privileges from the current identity until migration execution is separated and tested.

### 1.2 High-priority verified deployment risk — HTTP-only included edge

- **Severity:** High if directly exposed without a separate TLS edge.
- **Evidence:** [frontend/nginx.conf](./frontend/nginx.conf) listens on HTTP port 80 and proxies `/api/` to the backend without a TLS listener or redirect. [docker-compose.yml](./docker-compose.yml) publishes the frontend on port 80 by default. [api.js](./frontend/src/api.js) sends authentication through the API and attaches bearer authorization.
- **Impact:** If the stack is exposed to untrusted networks without an external TLS terminator, credentials and bearer tokens can be intercepted or modified in transit.
- **Deployment assumption:** An external TLS-terminating load balancer or reverse proxy could provide HTTPS, but none is configured or verified in this repository.
- **Recommended fix:** Terminate TLS at the approved public edge; redirect HTTP to HTTPS; set HSTS there; keep port 8080 and PostgreSQL port 5432 private; allow API ingress only from the trusted proxy/network.

### 1.3 Verified authentication hardening gap — no login throttling

- **Severity:** Medium.
- **Evidence:** [AuthController.java](./backend/src/main/java/com/employeehub/auth/AuthController.java) accepts login requests and authenticates credentials; [SecurityConfig.java](./backend/src/main/java/com/employeehub/security/SecurityConfig.java) permits the login endpoint. No rate limiter, progressive delay, lockout, or equivalent attempt control was found in the inspected source.
- **Impact:** Repeated password guessing may be attempted against accounts exposed by the eventual deployment.
- **Recommended fix:** Add account- and source-aware throttling or progressive delays. Avoid lockout-only designs that allow attackers to deny service by intentionally locking known users. Log and alert on suspicious attempts without logging passwords or bearer tokens.

### 1.4 Verified session limitation — no server-side token revocation

- **Severity:** Medium.
- **Evidence:** [App.jsx](./frontend/src/App.jsx) stores and removes the JWT in browser `localStorage`; no server logout/revocation endpoint or token-version/denylist mechanism was found. [application.yml](./backend/src/main/resources/application.yml) defaults token expiration to one hour.
- **Impact:** Removing the token during logout clears only that browser’s copy. A copied/stolen token remains valid until expiry, subject to account enabled/role checks.
- **Recommended fix:** Decide whether immediate logout/revocation is required. Options include a per-user token/session version, short-lived access tokens with revocable refresh sessions, or another reviewed revocation mechanism. Document residual access duration and rollout strategy.

### 1.5 Verified error disclosure configuration

- **Severity:** Medium.
- **Evidence:** [application.yml](./backend/src/main/resources/application.yml) sets `server.error.include-message: always`. [ApiExceptionHandler.java](./backend/src/main/java/com/employeehub/security/ApiExceptionHandler.java) handles several known exception types, but this setting affects the broader Spring error path.
- **Impact:** Exception messages may reveal internal implementation or operational details in HTTP error responses.
- **Recommended fix:** Override this to `never` in production and return generic client messages. Keep diagnostic detail in access-controlled server logs, with secrets and personal data redacted.

### 1.6 Production secrets and configuration are not established

- **Severity:** Medium operational security gap; actual deployment risk is unverified.
- **Evidence:** [application.yml](./backend/src/main/resources/application.yml) obtains database credentials and JWT secret from environment-backed values and has no JWT secret default. The repository has no production-specific application profile. [.env.example](./.env.example) contains placeholders; `.env` is Git-ignored.
- **Impact:** Environment variables are a configuration interface, not proof of secure production secret storage, delivery, rotation, or access separation.
- **Recommended fix:** Select an approved hosting-provider secrets manager or workload identity. Require mandatory production values at startup; validate JWT key strength, database TLS, explicit allowed CORS origin, storage root, and bootstrap-admin lifecycle. Keep credentials out of images, source, ordinary logs, and broadly shared environment files.
- **Not verified:** Actual `.env` contents, production secret store, rotation, host permissions, or environment variable values were not inspected.

### 1.7 MFA and password lifecycle gaps

- **Severity:** Medium policy-dependent hardening gap.
- **Evidence:** Source uses BCrypt with cost 12 and a 12-character minimum for newly created/bootstrap passwords. No MFA, password reset/change workflow, or privileged-account step-up authentication was found in the inspected implementation.
- **Impact:** Password-only authentication has weaker protection against credential theft, especially for Super Admin accounts.
- **Recommended fix:** Company should choose MFA/SSO requirements, prioritizing Super Admin and administrative roles. Define enrollment, recovery, emergency accounts, and lost-factor procedure. Consider breached-password checks and password lifecycle policy without imposing arbitrary frequent password changes.
- **Approval needed:** Company identity/security policy and provider/identity integration choice.

## 2. Source-inspected controls and authorization boundaries

These observations are from source review, not runtime endpoint tests.

### Authentication and JWT

- [JwtService.java](./backend/src/main/java/com/employeehub/security/JwtService.java) Base64-decodes the signing key, enforces a minimum decoded size of 32 bytes, signs tokens, and includes issued-at and expiry data. Parsing verifies the signed claims and validation checks subject and expiration.
- [JwtAuthenticationFilter.java](./backend/src/main/java/com/employeehub/security/JwtAuthenticationFilter.java) reloads the account on requests, rejects disabled accounts, and obtains the current database role rather than relying solely on a JWT role claim.
- [SecurityConfig.java](./backend/src/main/java/com/employeehub/security/SecurityConfig.java) configures stateless sessions, requires authentication except permitted login/health/OPTIONS routes, and configures one allowed CORS origin.
- Password hashing uses BCrypt strength 12 in `SecurityConfig.java`; user creation and bootstrap enforce a minimum 12-character password.

### Authorization

- [EmployeeController.java](./backend/src/main/java/com/employeehub/employee/EmployeeController.java) applies backend HR Admin/Super Admin method guards to employee writes, profile-photo access/write, qualification management, employment-history management, and activity history. Employee search and profile reads require authentication and use backend field-level Viewer redaction.
- [UserAdminController.java](./backend/src/main/java/com/employeehub/user/UserAdminController.java) is class-restricted to Super Admin.
- [DocumentController.java](./backend/src/main/java/com/employeehub/document/DocumentController.java) restricts uploads, replacements, metadata changes, and verification to HR Admin/Super Admin; document deletion to Super Admin; Viewer download requires both verification and explicit Viewer permission.
- Viewer document/profile behavior was recently covered by synthetic tests, but no runtime security tests were executed in this assessment.
- Activity reads are HR Admin/Super Admin-only in the current inspected implementation.

### CORS

- `SecurityConfig.java` allows one configured origin and enumerates methods and headers; no wildcard origin or credential allowance was found.
- The production origin value and actual browser/network behavior are unverified. CORS is not a substitute for API authorization or network restrictions.

### Document security

- [DocumentStorageService.java](./backend/src/main/java/com/employeehub/document/DocumentStorageService.java) enforces a 10 MB limit, restricts extensions, checks basic file signatures, generates server-side UUID keys, and normalizes/resolves paths under the configured storage root.
- Document bytes are stored in the configured private filesystem path, not served as a public static directory by the inspected API.
- Downloads require role/document authorization; missing document files produce a controlled not-found response. Profile-photo reads are role-restricted and check file existence.
- Replacement resets document verification and Viewer-download authorization.
- No path traversal or public static upload-serving issue was identified in the inspected code.
- **Potential consistency risk:** File writes and database metadata writes are separate operations. A failure between them can leave an orphaned file or a metadata row whose file is missing. No malware scanning or robust content parsing was found. These deserve operational safeguards, but no exploit was demonstrated.

## 3. Potential risks and unverified assumptions

| Item | Status | Risk / next check |
|---|---|---|
| Actual production TLS | **NOT VERIFIED** | Confirm external HTTPS termination, redirect, HSTS, and secure proxy-to-API path. |
| Actual PostgreSQL role privilege | **NOT VERIFIED for a live deployment** | Compose initialization convention implies risk for a new Compose volume; inspect target role grants only with approved read-only access later. |
| Separate migration account works with V1–V5 | **NOT VERIFIED** | Test on isolated PostgreSQL with runtime and Flyway identities separated before rollout. |
| Database TLS and private network | **NOT VERIFIED** | Provider-specific configuration must require TLS and deny public DB access. |
| Secrets manager and key rotation | **NOT VERIFIED** | No selected provider or production secret delivery was established. |
| Login throttling/MFA/token revocation | No implementation found in inspected source | Add/decide before production exposure based on risk and company policy. |
| Viewer privacy policy | Backend redaction is implemented, but remaining visible fields require policy acceptance | Confirm email, skills, reporting manager, qualifications, and approved document metadata are appropriate for organization-wide Viewers. |
| Malware scanning | No scanner found | Choose a private scanning/quarantine approach before accepting real employee certificates. |
| File/database consistency | Separate writes, no reconciliation utility found | Add tested report-only reconciliation and recovery procedure; no automatic deletion. |
| Production logging/monitoring | Not established by repository | Confirm access controls, retention, alerting, and avoidance of PII/token leakage. |

## 4. Recommended remediation order

### Stage 0 — Decisions and deployment facts

1. Select the hosting provider/platform and identify whether TLS terminates at a managed load balancer, reverse proxy, or platform edge.
2. Approve identity/MFA, session revocation, login throttling, error disclosure, secret storage, CORS origin, network, and database-role policies.
3. Document the real production database service/version, network boundaries, secret manager, and recovery owner. No production environment was inspected here.

### Stage 1 — Database least privilege

1. Design bootstrap/admin, migration, and runtime roles with explicit grants.
2. Configure Flyway to use separate migration credentials while JPA/application queries use runtime credentials.
3. Test V1–V5 from an empty isolated PostgreSQL database using the migration identity.
4. Test runtime CRUD against a test schema using the runtime identity and prove it cannot create roles, create databases, or alter schema.
5. Prepare a non-destructive transition plan for existing deployments; never recreate or reset a production volume to change roles.

### Stage 2 — Edge and production configuration

1. Configure HTTPS at the chosen edge, HTTP redirect, HSTS, and trusted proxy headers.
2. Keep PostgreSQL and API ports private; allow ingress only from approved networks.
3. Add a production profile with safe error responses and mandatory configuration validation.
4. Deliver secrets through the approved secrets manager/workload identity and document rotation and bootstrap-admin removal/rotation.

### Stage 3 — Authentication hardening

1. Add login throttling/progressive delays with careful abuse resistance and monitoring.
2. Decide and implement MFA/SSO for privileged accounts or explicitly document accepted risk.
3. Choose token strategy: short-lived access plus revocable refresh session, token version, or another reviewed approach.
4. If migrating from `localStorage` to cookies, use `HttpOnly`, `Secure`, and an appropriate `SameSite` policy; add CSRF protections for cookie-authenticated state-changing requests. Plan a controlled token/session migration, expiration, and fallback window so existing sessions are not unexpectedly broken.
5. Keep frontend role-based hiding as UX only; retain backend enforcement.

### Stage 4 — Document controls and release verification

1. Evaluate malware scanning/quarantine and robust file validation.
2. Add/test report-only reconciliation for storage keys, missing files, orphaned files, and checksums.
3. Run automated unit/integration tests, deployment smoke tests, dependency scans, and security tests in isolated environments.
4. Obtain security, HR/privacy, infrastructure, and service-owner sign-off before production use.

## 5. Tests required per remediation

All tests must use synthetic data and isolated databases/storage. Do not test destructive behavior against development or production systems.

| Fix / control | Required tests |
|---|---|
| Separate database roles | PostgreSQL integration test: Flyway V1–V5 succeeds with migration role; application starts and CRUD works with runtime role; runtime cannot create roles/databases, alter schema, or access unrelated schemas; verify grants after setup. |
| Production HTTPS/network | Deployment smoke test: HTTP redirects to HTTPS; valid TLS certificate/hostname; HSTS present; frontend login/API use HTTPS; direct external connections to 8080/5432 fail; trusted proxy headers cannot be spoofed. |
| Safe error responses | Production-profile test forces handled and unhandled errors and asserts response bodies omit exception messages, stack traces, SQL, file paths, and secrets while protected logs retain useful diagnostics. |
| Secret validation/management | Startup tests fail clearly when JWT/database/CORS/storage production settings are absent or invalid; test secret delivery without logging values; verify rotation runbook and no secrets in image/build artifacts. |
| Login throttling | Repeated synthetic failed-login tests verify limits/delays, successful login behavior after policy window, account/source abuse resistance, and no username enumeration. |
| MFA/SSO if selected | Enrollment, challenge, recovery, lost-factor, role-specific enforcement, emergency access, and logout tests. |
| Revocation/session model | Issue synthetic token/session, revoke/logout, confirm protected API rejects it; verify expiry, disabled account, and role changes take effect as intended. |
| Cookie migration if selected | Cookie flags `HttpOnly`, `Secure`, `SameSite`; CSRF denial/acceptance cases; CORS credentials allowlist; cross-site requests denied; session migration and logout tests. |
| Backend authorization | Direct API tests for Super Admin, HR Admin, Viewer, disabled, and unauthenticated users across employee CRUD, photo, qualifications, history, activity, document upload/replace/download/delete, user administration, reports, and departments. |
| Viewer redaction | Assert sensitive personal/narrative fields absent/null from profile/search/dashboard and alternative APIs; verify activity/photo denial and explicitly authorized verified document access only. |
| Upload validation | Test size boundary, empty files, extension/signature mismatches, malformed files, path traversal filenames, Unicode/control filenames, MIME spoofing, and safe error responses. |
| Malware scanning | If adopted: clean, malicious test fixture, scanner unavailable, timeout, quarantine, and no-download-before-scan scenarios. |
| File/database consistency | Inject failures between file storage and DB save using synthetic uploads; verify reconciliation reports orphans/missing files without automatic deletion and cleanup remains disabled. |
| CORS | Browser/integration tests confirm only configured production origin receives allowed CORS responses; disallowed origins and methods/headers are denied. |
| Logs and monitoring | Verify no passwords, JWTs, sensitive document contents, or unnecessary PII in logs; alerts fire for auth spikes, backup/storage errors, and service failures. |

## 6. Changes by ownership and approval

### Can be implemented and tested locally first

Subject to code-change approval, these can be developed with synthetic data without production resources:

- Flyway-specific datasource credentials and role-aware configuration changes, validated against isolated PostgreSQL.
- Generic production-safe error handling and configuration validation.
- Login throttling implementation and synthetic API tests.
- Token/session revocation design and test implementation.
- Backend authorization regression tests and upload-validation tests.
- Frontend auth storage migration code, but only after cookie/session design and UX are approved.
- Report-only file/database reconciliation utility with temporary test storage.

### Requires production hosting/provider decisions

- TLS termination, domain/certificate, redirects/HSTS, proxy headers, network firewall/security groups, private database/API ingress.
- Production secret manager/workload identity, rotation, managed database TLS, provider logging/monitoring, and backup/recovery identities.
- Cookie domain/SameSite behavior and trusted origin configuration for the actual production domain.
- MFA/SSO provider integration and operational recovery process.

### Requires explicit company/security/privacy approval

- MFA or SSO policy, password policy, login rate/lockout thresholds, and session revocation behavior.
- Viewer-visible fields and organization-wide profile scope.
- Cookie-based auth/session changes and migration/forced sign-out policy.
- Data retention, audit-log retention, incident response, and malware scanning treatment for employee documents.
- Any production access, user/account changes, database role grants, network changes, or deployment.

## 7. Files likely requiring changes after approval

Potential scope only; no files were changed in this assessment.

- [docker-compose.yml](./docker-compose.yml) — distinct DB bootstrap/runtime configuration and private service networking for local/Compose patterns.
- [application.yml](./backend/src/main/resources/application.yml) and a future production profile — safe error behavior, datasource/Flyway credentials, TLS, mandatory production values, trusted proxy settings.
- [backend/src/main/resources/db/migration/](/C:/Users/visha/OneDrive/Desktop/GES-employee-management-system/backend/src/main/resources/db/migration) — only if the approved database-role provisioning strategy truly requires SQL grants in controlled migrations; prefer infrastructure/bootstrap provisioning for role passwords and avoid committing credentials.
- [SecurityConfig.java](./backend/src/main/java/com/employeehub/security/SecurityConfig.java), [AuthController.java](./backend/src/main/java/com/employeehub/auth/AuthController.java), [JwtService.java](./backend/src/main/java/com/employeehub/security/JwtService.java), authentication filter and user services — throttling, MFA/SSO hooks, revocation/session changes.
- [frontend/src/App.jsx](./frontend/src/App.jsx), [frontend/src/api.js](./frontend/src/api.js), and login UI — token/cookie migration, CSRF handling, logout.
- [DocumentStorageService.java](./backend/src/main/java/com/employeehub/document/DocumentStorageService.java), [DocumentController.java](./backend/src/main/java/com/employeehub/document/DocumentController.java), and storage tests — scanning/reconciliation/consistency if selected.
- [frontend/nginx.conf](./frontend/nginx.conf), deployment/IaC files, and [README.md](./README.md) — only after provider, domain, and edge architecture are selected.
- Backend integration tests under `backend/src/test/` and deployment smoke/security test scripts.

## 8. Prioritized release gate

Before any real employee data is imported:

- [ ] Separate and test DB bootstrap, Flyway migration, and runtime roles.
- [ ] Confirm HTTPS at a production edge and private access to API/database.
- [ ] Establish production secret delivery, rotation, and safe configuration validation.
- [ ] Disable exception-message disclosure in production.
- [ ] Add and verify online login abuse controls; decide MFA/SSO and privileged-account protection.
- [ ] Approve token storage/revocation strategy and migration behavior.
- [ ] Run direct API authorization and Viewer redaction regression tests.
- [ ] Decide document malware scanning and file/database reconciliation safeguards.
- [ ] Verify backups and isolated recovery independently (covered by the separate backup/DR approval process).
- [ ] Obtain security, privacy/HR, infrastructure, and business approval for production launch.

## 9. Assessment limitations and final status

- **Source/configuration findings:** Reviewed Compose, base/test application configuration, Spring Security/JWT/authentication patterns, user administration, employee/document APIs, frontend auth handling, CORS, document storage, migrations, and README deployment guidance.
- **Runtime verification:** None. No application services were started; no tests, database connections, network scans, or production checks were run for this plan.
- **Deployment assumptions:** Actual TLS termination, firewall/network rules, database grants, secret manager, provider, production domain, logging, and monitoring are unknown.
- **Data safety:** No database was accessed or changed; no real employee information or secret values were used; no source or configuration was modified.
- **Cleanup:** Automatic document cleanup was not enabled or invoked.

**Conclusion:** Do not treat the repository as production-ready for confidential employee data until the critical deployment dependencies and high-priority role/transport gaps are resolved, tested in isolation, and approved. This document is a plan only. Stop for review before implementation.
