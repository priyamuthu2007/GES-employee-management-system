# EmployeeHub Backup and Disaster Recovery Requirements

**Phase:** 1 — Requirements approval  
**Status:** Approved as the planning baseline only; implementation is not authorized and operational values remain pending  
**Scope:** Production PostgreSQL data and private employee document storage for an organization of approximately 81 employees  
**Prepared:** 2026-11-26

This document records project configuration observed in the repository and decisions the company must make before backup or recovery implementation. It does not configure or provision any backup service.

## A. Backup and recovery objectives

### Definitions

- **Recovery Point Objective (RPO):** The maximum acceptable amount of recent data that could be lost, measured as time between the last recoverable consistent point and the incident.
- **Recovery Time Objective (RTO):** The maximum acceptable time from declaring an incident until the application and its data are verified and available to authorized users.

RPO and RTO apply to both PostgreSQL and document storage. A database-only RPO is insufficient if document files cannot be recovered to a compatible point.

### Options for company approval

| Objective | Option | Meaning and likely operational implications |
|---|---|---|
| RPO | 5 minutes | Low potential data loss; requires continuously archived WAL, frequent monitoring, and document versioning/coordinated recovery capable of meeting the same target. |
| RPO | 15 minutes | Moderate protection target; still requires continuous WAL archiving and a tested way to recover corresponding document versions. |
| RPO | 24 hours | Lower operational complexity may be possible with daily backups, but a full day of employee, audit, or document changes could be lost. |
| RTO | 4 hours | Requires prepared recovery access, tested automation/runbooks, available personnel, and infrastructure that can be provisioned quickly. |
| RTO | 8 hours | Allows more manual recovery while targeting same-business-day service restoration. |
| RTO | 24 hours | Lower readiness burden, but may be unsuitable if EmployeeHub is needed for routine work or urgent certificate access. |

These are options, not final targets. The company must approve one RPO and one RTO and confirm that budget, staffing, hosting, and provider capabilities can meet them.

## B. Backup retention

Backup retention and legal/operational employee-record retention are separate policy decisions. The following periods require approval:

| Data or history | Decision required |
|---|---|
| PostgreSQL base backups | How many daily, weekly, and monthly recovery points to retain; which backups are immutable; and whether a separate long-term archive is required. |
| WAL archive and PITR | How long continuous WAL must remain available for point-in-time recovery. WAL retention must cover the approved PITR window and be monitored for gaps. |
| Employee document backups | How long current files and prior file versions must remain recoverable, including the retention period for encrypted off-site copies. |
| Document replacement history | How long prior document bytes and `replaced_document_files` metadata must be retained. The project currently defaults replacement retention to 90 days, but that is not an approved company policy. |
| Soft-deleted employee documents | How long soft-deleted document records and their file bytes must be retained, and what process authorizes eventual permanent removal. The application marks a document deleted and preserves the file; that does not define the company’s full retention or legal-hold policy. |
| Long-term archive | Whether records must be retained beyond operational backup windows for legal, regulatory, contractual, or business reasons; identify archive format, access, and restoration expectations. |

The project has `DOCUMENT_RETENTION_DAYS` and `DATABASE_BACKUP_RETENTION_DAYS` settings with defaults of 90 days. The application checks that configured document retention is not shorter than the configured database-backup retention. This is a configuration constraint only; it does **not** create database backups, archive WAL, or retain document backup versions. The actual approved values and relationship between these policies remain **PENDING**.

## C. Backup provider and region

The current application uses PostgreSQL and a private filesystem/Docker volume, so it can be paired with managed PostgreSQL PITR and encrypted object storage or with a self-managed PostgreSQL backup system and compatible object storage. Suitable options to evaluate include:

- **AWS:** Amazon RDS for PostgreSQL automated backups/PITR with Amazon S3 for encrypted, versioned document and backup objects.
- **Microsoft Azure:** Azure Database for PostgreSQL backup/PITR with private Azure Blob Storage.
- **Google Cloud:** Cloud SQL for PostgreSQL backups/PITR with private Cloud Storage.
- **Self-managed or S3-compatible storage:** PostgreSQL backup tooling such as pgBackRest or Barman with a supported private object-storage destination. Confirm the provider supports the required encryption, access logging, immutability/versioning, recovery throughput, and geographic separation.

No provider has been selected, contracted, or provisioned. Company decisions include:

1. Cloud/provider choice and responsibility for managed PostgreSQL versus self-managed PostgreSQL.
2. Primary backup storage region and whether a second region is required.
3. Required geographic and account/project separation from production.
4. Data residency, privacy, and cross-border transfer restrictions.
5. Provider availability, support response, service limits, export formats, and dependencies during a regional or account-level outage.
6. Expected restore throughput and any additional costs for cross-region transfer, object retrieval, or long-term archive.

## D. Encryption and access control

The implementation must meet requirements approved by the company and security owner:

- Encrypt PostgreSQL backups, WAL, and document backups **at rest** using provider-managed or customer-managed keys approved by the company.
- Use TLS for database backup transfer, storage API access, and administrative connections **in transit**.
- Assign a named key owner; document key creation, rotation schedule, revocation, recovery access, and break-glass procedures. Rotation must not make retained backups unreadable.
- Separate **application**, **database runtime**, **backup writer**, **restore operator**, and **encryption-key administrator** identities. Use least privilege and avoid using the application database role for backup administration.
- Restrict backup deletion and lifecycle changes; consider immutable retention and multi-party approval for destructive backup actions.
- Assign separate permissions for writing backups and restoring them. Restore access should be granted only to approved responders and logged.
- Store database, provider, and encryption credentials in an approved secrets manager or protected workload identity mechanism, not in application images or ordinary application containers.
- Require MFA for human administrators and audit privileged backup, restore, key, and retention-policy operations.

The repository’s `.env.example` contains placeholders for database and JWT credentials and storage-retention settings. `.env` is ignored by Git. These facts do not verify production secret storage, backup encryption, transport encryption, key ownership, credential rotation, or administrator access controls. All are **NOT VERIFIED** for a production environment.

## E. Recovery responsibilities

The company must name individuals or on-call groups for each role before production approval:

| Role | Responsibility |
|---|---|
| Incident commander / recovery initiator | Detects or receives the incident, declares the recovery process, records the incident timeline, and coordinates technical responders. |
| Business/data recovery approver | Approves the recovery point and acceptable data-loss window; authorizes recovery when employee-record integrity or privacy is implicated. |
| PostgreSQL recovery administrator | Selects and restores the approved base backup and WAL/PITR point into an isolated recovery environment; verifies database health, ownership, permissions, and Flyway history. |
| Private document-storage recovery administrator | Restores private document objects/files, versions, ACLs, metadata, and encryption access into isolated storage. |
| Data/application verifier | Verifies employee-document relationships, storage-key resolution, checksums, replacement-retention records, soft-deleted records, audit history, and application behavior using approved procedures. |
| Service owner / operation approver | Reviews verification evidence, approves the recovered service for authorized user access, and coordinates communications and follow-up actions. |

The same person should not unilaterally approve and execute a destructive production restore where separation of duties is practicable. The company must define escalation and emergency access procedures.

## F. Backup consistency requirements

PostgreSQL and private file storage are separate persistence systems. A database snapshot and a file snapshot taken at unrelated times can produce database rows whose files are missing, or storage objects that no longer have corresponding database references.

The backup and recovery design must:

1. Associate each database recovery point (timestamp and, where applicable, WAL/LSN) with document snapshot/version identifiers in a protected manifest.
2. Use a coordinated snapshot/write-pause procedure or a storage design with durable versioning and a write journal so that uploads and replacements during backup are recoverable.
3. Preserve UUID storage keys exactly; restore the private storage hierarchy, permissions, and object metadata required by the application.
4. Verify that database document and profile-photo references resolve to restored files. Report orphaned files separately; do not silently delete them.
5. Verify file checksums against recorded or generated backup manifests.
6. Verify employee-document and document-qualification relationships, document authorization/verification metadata, and employee ownership.
7. Preserve Flyway schema history, `replaced_document_files` replacement and retention metadata, soft-delete fields, and `employee_activity` audit history.
8. Restore database and file storage to a compatible recovery point before allowing application traffic.
9. Keep automatic document cleanup disabled throughout restore drills unless there is a separate, explicit company approval and controlled test plan.

The project stores document keys and metadata in PostgreSQL and stores file bytes in private storage. Flyway V1–V5 include the employee/document/qualification/department schema and replacement-retention table. No project configuration currently coordinates database and file backup points.

## G. Monitoring and operational requirements

The production backup service and runbooks must provide:

- Success and failure alerts for base backups, WAL archiving, document snapshots, encryption, and restore verification.
- Detection and alerting for missing, delayed, incomplete, corrupt, or unexpectedly small backups; missing WAL segments; and failed checksum/integrity checks.
- Monitoring of backup storage capacity, growth, retention/lifecycle operations, and projected exhaustion.
- Access logging for backup reads/writes, restores, deletions, key access, and retention-policy changes.
- An assigned alert owner and escalation path, including coverage outside normal business hours according to the approved RTO.
- Regular isolated restore drills for PostgreSQL and private files together, including verification described in Section F.
- A written recovery test record containing date, backup identifiers, recovery point, measured RPO/RTO, checks performed, exceptions, approving/reviewing roles, and remediation owner/due date.
- Periodic review of provider access, recovery credentials, encryption-key usability, retention settings, and runbook accuracy.

The project exposes an application health endpoint and has a Docker database health check. These are not backup-job monitoring, WAL monitoring, storage-integrity monitoring, or restore-drill evidence. Backup alerting, ownership, and recovery test records are **NOT VERIFIED** in the project.

## Existing project configuration reviewed

- [docker-compose.yml](./docker-compose.yml) pins the Compose database image to `postgres:16-alpine`. The README describes local PostgreSQL 16+; that does not establish a production server or provider version.
- Compose uses separate named volumes: `employeehub_database` at `/var/lib/postgresql/data` and `employeehub_uploads` at `/app/private-uploads`. Named volumes are persistence, not independent backups.
- Compose creates database `employeehub` and uses role `employeehub`; the API connects to the database service on port 5432 using that role. No database or volume backup job is configured.
- The API’s Compose storage path is `/app/private-uploads`; its local default is `./private-uploads`. The separate `postgres-test` profile uses a test-specific database URL and storage path and explicitly disables cleanup.
- Flyway migration files V1–V5 are present. They define employees, qualifications, employee documents, activity, employment history, departments, document qualification linkage, department activation, and replaced-document retention metadata. No backup behavior is defined in these migrations.
- Automatic document cleanup defaults to disabled in [application.yml](./backend/src/main/resources/application.yml) and is disabled in the isolated PostgreSQL test profile. This requirements document does not change it.
- The repository contains no verified `pg_dump`, `pg_basebackup`, WAL archiving, PITR, scheduled backup, off-site storage, or backup encryption configuration. Prior isolated backup/restore test reports are historical test results and do not establish an active production backup capability.

## Approval tracking

### Approval status

- **Planning baseline:** Approved for documentation and planning purposes only.
- **Operational requirements:** Pending company stakeholder review and approval. No operational value, approver, or approval date has been recorded.
- **Phase 2 implementation:** Not authorized. Do not implement, provision, or activate backup/recovery infrastructure or jobs until the operational decisions below are explicitly approved.

The approved planning baseline does not imply approval of any proposed option. “Pending” is intentional; no approval details have been inferred.

### Operational decision register

| Decision | Proposed options | Final approved value | Approver name/role | Approval date | Supporting comments | Status |
|---|---|---|---|---|---|---|
| RPO | 5 minutes; 15 minutes; 24 hours; one value covering both database and documents | Pending | Pending | Pending | Must reflect acceptable data loss for PostgreSQL and documents at a consistent recovery point. | Awaiting approval |
| RTO | 4 hours; 8 hours; 24 hours | Pending | Pending | Pending | Confirm staffing, provider capability, and recovery verification fit the selected target. | Awaiting approval |
| Backup provider | AWS; Microsoft Azure; Google Cloud; self-managed PostgreSQL plus compatible object storage | Pending | Pending | Pending | Evaluate support, recovery dependencies, security controls, costs, and operational ownership. | Awaiting approval |
| Backup region | Same-region only; separate region in same geography; approved cross-geography region subject to residency policy | Pending | Pending | Pending | Identify primary and secondary regions and confirm data-residency requirements. | Awaiting approval |
| Database retention | Example options: 14, 35, or 90 days of PITR; weekly/monthly archive decision required | Pending | Pending | Pending | Decide base-backup, WAL/PITR, and long-term archive periods separately as needed. | Awaiting approval |
| Document retention | Example options: 90 days, 1 year, or policy-defined; separately decide replacement and soft-delete retention | Pending | Pending | Pending | Keep operational backup/version retention distinct from employee-record and legal retention. | Awaiting approval |
| Encryption/key ownership | Provider-managed keys; customer-managed KMS/HSM keys; define owner, rotation, and break-glass access | Pending | Pending | Pending | Specify key owner, rotation, recovery access, and separation of duties. | Awaiting approval |
| Recovery roles | Assign incident initiator, business approver, PostgreSQL administrator, storage administrator, verifier, and service-resumption approver | Pending | Pending | Pending | Assign named people or on-call groups and document escalation and emergency access. | Awaiting approval |

## Phase 1 risks and dependencies

- No recovery objective, provider, region, retention schedule, encryption-key owner, or accountable recovery roles have been approved.
- RPO depends on continuous WAL archiving and compatible document-version recovery, not just periodic full database dumps.
- RTO depends on provider availability, recovery credentials, encryption-key access, infrastructure provisioning, personnel, and tested procedures.
- A `DATABASE_BACKUP_RETENTION_DAYS` environment variable does not create backups; relying on it as proof of backup capability would leave production unprotected.
- Database and document storage are independent volumes. Recovering only one can make certificates unavailable or leave extra unreferenced files.
- The current PostgreSQL Compose image is version 16; the production PostgreSQL version and provider compatibility remain **NOT VERIFIED**.
- Document, replacement, soft-delete, backup, and legal/archive retention policies may differ and require company and legal/compliance review.
- Historical isolated tests do not demonstrate current production backup jobs, encryption, off-site copies, alerts, or recoverability.

**Approval gate:** Do not implement or provision Phase 2 backup and recovery infrastructure until the company has recorded approved values and named owners in the decision register above.
