# EmployeeHub Backup and Disaster Recovery Implementation Plan

**Status:** Read-only architecture plan; Phase 2 implementation is not authorized  
**Requirements baseline:** Phase 1 planning baseline approved; operational decisions remain pending  
**Scope:** PostgreSQL and private employee document storage for approximately 81 employees  
**Prepared:** 2026-11-26

> This plan contains technical recommendations only. It does not record company approval, provision infrastructure, configure backups, or authorize production changes. Do not begin implementation until the approval gate in Section 4 is satisfied.

## Executive summary

The fastest safe route is to use one managed cloud provider for PostgreSQL and private object storage, provided the company already has an approved cloud account, region, security baseline, and operational owner. Managed PostgreSQL with continuous WAL/PITR removes most database backup operations; private versioned object storage protects uploads and profile photos. A small external infrastructure/runbook layer can then coordinate database recovery points with object versions, alert on failures, and run isolated restore drills. This requires no database schema change and likely no core application rewrite.

No cloud provider, production hosting environment, backup tools, scheduled backup jobs, WAL archiving, off-site destination, encryption configuration, or restore automation were found in the repository. Do not assume one exists outside the inspected project.

If there is no approved cloud provider, do not select one solely for speed. Compare AWS, Azure, Google Cloud, and a self-managed option against company identity, data-residency, support, and cost requirements. The simplest maintainable option will usually be the managed PostgreSQL plus private object storage offering from whichever provider the company approves.

**Technical recommendation for planning:** target a proposed 15-minute RPO and 4-hour RTO; managed PostgreSQL PITR with 35-day proposed recovery retention; private versioned object storage with a separately approved document retention policy; provider-managed encryption initially if company key policy permits; and separated least-privilege backup/restore roles. All are recommendations, not approved values. These choices must not be encoded or implemented until stakeholders approve them.

## 1. Existing architecture findings

### Application and persistence

- The project is a React/Vite frontend with a Spring Boot API and PostgreSQL persistence.
- [docker-compose.yml](./docker-compose.yml) uses `postgres:16-alpine`. The README describes local PostgreSQL 16+, but no production PostgreSQL version or hosting service is established.
- Compose defines separate named volumes:
  - `employeehub_database` mounted at `/var/lib/postgresql/data`.
  - `employeehub_uploads` mounted at `/app/private-uploads`.
- The API connects to the `database` Compose service on port 5432 as `employeehub`. Compose uses `POSTGRES_USER: employeehub` to initialize PostgreSQL and also configures the API with `DATABASE_USER: employeehub`. The official PostgreSQL container convention initializes this user as a superuser. This is a material least-privilege risk for a Compose production deployment; it has not been verified against a running deployment.
- The database volume is persistent storage, not a backup. Compose contains no backup sidecar/job, volume snapshot configuration, WAL archive, or off-site storage.
- [application.yml](./backend/src/main/resources/application.yml) sets Hibernate schema handling to `validate` and imports an optional adjacent `.env` during local runs. Production secrets handling is not established by this configuration.
- [application-postgres-test.yml](./backend/src/main/resources/application-postgres-test.yml) targets a separately configured test database and storage location, enables Flyway, and explicitly disables document cleanup.

### Document storage and lifecycle

- Compose sets `STORAGE_LOCATION=/app/private-uploads`; outside Compose the application default is `./private-uploads`.
- [DocumentStorageService.java](./backend/src/main/java/com/employeehub/document/DocumentStorageService.java) writes PDF/JPG/JPEG/PNG files using UUID-based keys to a normalized private filesystem root. PostgreSQL holds their keys and metadata.
- [DocumentController.java](./backend/src/main/java/com/employeehub/document/DocumentController.java) uploads file bytes and then saves document metadata; database and filesystem writes are separate operations. A process/storage/database failure between these operations can leave an orphan file or a database record without a usable file.
- Replacements record the previous key in PostgreSQL and change the active key. V5 stores replacement timestamps, retention deadline, cleanup state, and associated identifiers in `replaced_document_files`.
- Soft deletion marks a document deleted, revokes Viewer access, and retains its file. The repository does not establish a separate policy for eventual permanent deletion of soft-deleted files.
- [DocumentRetentionService.java](./backend/src/main/java/com/employeehub/document/DocumentRetentionService.java) defaults replacement retention to 90 days, checks that document retention is not shorter than the configured backup-retention value, and does no scheduled cleanup unless explicitly enabled. `DATABASE_BACKUP_RETENTION_DAYS` is a comparison setting; it does not operate backups.
- Automatic document cleanup is disabled by default. This plan does not authorize or recommend enabling it as part of backup implementation.

### Schema and migration history

Flyway migrations V1–V5 are present under `backend/src/main/resources/db/migration/`:

- V1 creates users, employees, qualifications, employee documents, activity history, and employment history.
- V2 links documents to qualifications.
- V3 adds departments and employee department references.
- V4 adds department activation.
- V5 adds replaced-document retention records.

Flyway history resides in PostgreSQL and should be preserved by database-level backups. No migration contains backup or external storage configuration. A backup design should not require a schema migration.

### Existing backup, cloud, and secret-management evidence

- Repository searches found no configured `pg_dump`, `pg_basebackup`, pgBackRest/Barman, WAL archiving, PITR, backup scheduler, off-site backup destination, checksum manifest, or restore automation.
- No AWS, Azure, Google Cloud, managed PostgreSQL, or object-storage provider integration/configuration was found. Provider choice and production host are **NOT VERIFIED**.
- `.env.example` contains placeholders for database/JWT/bootstrap credentials, application port/origin, document retention, a `DATABASE_BACKUP_RETENTION_DAYS` value, and cleanup enablement. `.env` is ignored in Git. Neither fact proves secure production secret management.
- README documents manual local startup and migration verification, not production backup/restore operations.
- Historical isolated backup/restore test reports in conversation are not evidence of an active production backup service and were not reproduced for this read-only assessment.

## 2. Recommended architecture

### Preferred: managed PostgreSQL and private object storage

Select one approved provider and region, then use:

1. **Managed PostgreSQL** with automated base backups, continuous WAL/PITR, encryption, private network access, and provider health/backup events. Keep application runtime credentials separate from migration and backup identities.
2. **Private object storage** for document and photo bytes, with versioning enabled, encryption, private endpoints/policies, access logs, and a separate backup/recovery role.
3. **Cross-account/project or separately controlled backup destination**, preferably geographically separate if residency rules permit. Use immutable retention where supported and approved.
4. **Infrastructure-as-code and a runbook** in the company’s chosen platform/tooling, plus small provider-neutral validation scripts where practical. Do not place backup credentials in the application container.
5. **Recovery manifest** mapping a PostgreSQL recovery timestamp/LSN to the corresponding document object version/snapshot, manifest checksum, and backup job identifiers.
6. **Alerts** from provider backup/WAL events and storage monitoring to a named owner. Keep a second channel for critical failures.
7. **Isolated restore environment** with independent database, storage, network, and credentials; no production write access during drills.

This architecture avoids running a database backup appliance or operating a second PostgreSQL cluster solely for backup. It is the preferred fast path only if an approved cloud account and operational capability already exist. Otherwise, infrastructure onboarding and approval may dominate the timeline.

### Provider comparison if none is already approved

| Option | Fit with current application | Advantages | Trade-offs / checks |
|---|---|---|---|
| AWS RDS for PostgreSQL + private S3 | PostgreSQL and filesystem storage can be used without an application rewrite; migration of existing local files/database would be a separate approved project. | Managed PostgreSQL backups/PITR; mature object versioning, encryption, access policies, logging, and automation options. | Verify region/residency, account controls, restore process, object version lifecycle, cost for backups, requests, retrieval, cross-region transfer, and support. |
| Azure Database for PostgreSQL + private Blob Storage | Compatible through PostgreSQL protocol and object storage integration/design. | Managed backup/PITR and private object storage can share Azure identity, policy, and monitoring. | Verify region/residency, Blob versioning/immutability semantics, managed-service restore limits, identity setup, cost, and operational expertise. |
| Google Cloud SQL for PostgreSQL + private Cloud Storage | Compatible through PostgreSQL protocol and object storage integration/design. | Managed backup/PITR and private storage/monitoring in one provider environment. | Verify region/residency, object version lifecycle/retention, managed-service restore constraints, identity setup, cost, and operational expertise. |
| Self-managed PostgreSQL + pgBackRest or Barman + S3-compatible/object storage | Closest to current Compose/local PostgreSQL model; may keep a VM/container deployment. | Provider portability and explicit backup control; can use established PostgreSQL base backup/WAL tooling. | Highest operational burden: PostgreSQL upgrades, replication/storage failure domains, WAL monitoring, patching, restore expertise, encryption, and on-call ownership. A Compose volume alone is not sufficient. |

No actual prices are stated. Obtain provider quotes/calculators for database instance/storage, backup/PITR storage, object versions, requests, retrieval, cross-region transfer, logging, KMS operations, support plans, and isolated recovery capacity.

### Database backup operation

- Use provider-native automated base backups plus continuous WAL archiving/PITR, or (if self-managed is approved) pgBackRest/Barman with scheduled base backups and continuous WAL archive.
- Keep database backup access independent of the application account. Grant runtime only required DML privileges; use separate controlled migration and backup identities.
- Validate backup completion, WAL continuity, backup age, and provider-reported recoverability. A successful scheduled snapshot alone does not prove a usable PITR chain.
- Preserve PostgreSQL major version compatibility and document extension/parameter dependencies. Test restore before a major-version upgrade.
- Keep Flyway history and schema with the database restore. After restore, validate Flyway history and application schema compatibility; do not casually repair or rerun migrations against recovered data.

### Document backup and consistency

- Prefer moving document bytes to private, versioned object storage as a separately approved architecture change; alternatively snapshot/back up the existing `employeehub_uploads` volume using a tool that preserves permissions and names.
- Preserve existing UUID keys and private access controls. Enable object versioning or immutable snapshots, and encrypt both primary and backup copies.
- Record checksums and object version IDs. Include profile photos, active certificate bytes, replacement-retention files within policy, and soft-deleted files according to separately approved retention rules.
- Pair each database PITR recovery point with the storage snapshot/object version set in a protected manifest. For file writes concurrent with snapshots, either briefly pause uploads/replacements or use object versioning plus an operation journal/snapshot watermark so the selected set is complete.
- Restore database and documents together. Reconcile active `storage_key` and photo references to files, verify employee/qualification relationships, calculate/compare checksums, and report unreferenced files without deleting them.
- Preserve replacement history (`replaced_document_files`), soft-delete metadata, audit history (`employee_activity`), and Flyway history through PostgreSQL recovery.
- Do not enable cleanup during backup validation or restore drills. If cleanup is ever considered later, require explicit retention policy approval and prove that backup/restore and legal-hold behavior remain correct first.

#### Application changes: likely scope

The preferred object-storage design needs a storage-provider adapter/configuration, a migration/copy strategy for existing files, and tests for authorized downloads, upload/replacement consistency, object version retention, and missing-object behavior. This is a contained application change, but not necessary if filesystem volume snapshots are accepted and can meet the approved objectives.

Backup scheduling, WAL, encryption, provider IAM, alerts, and infrastructure can be implemented outside the application through managed-service configuration and infrastructure-as-code. The application should not own backup credentials or initiate broad database backups.

Potential additional small application/operations work:

- A read-only reconciliation command/job to enumerate active database file references, missing files, and unreferenced files, with reporting only by default.
- Recording checksums at upload time or in a manifest may require a schema change if checksums need durable per-file storage. Avoid schema changes unless the selected storage design requires them; a backup manifest can otherwise record checksums externally.
- A coordinated upload journal/write-pause or storage version watermark may require application or proxy changes if provider snapshots alone cannot meet consistency requirements.

No code changes are authorized by this plan.

## 3. Decision recommendations (not company approvals)

The estimated complexity below is relative planning effort, not a delivery commitment. It assumes access to an existing approved cloud account, engineering/operations owner, and no data-residency blocker. If any assumption is false, schedule and complexity increase.

| Decision | Technical recommendation | Why suitable | Complexity | Operational disadvantages | Cost factors to check | Company approval |
|---|---|---|---|---|---|---|
| RPO | **Propose 15 minutes** for database and documents, measured at a consistent point. Consider 5 minutes only if business impact warrants the added monitoring/coordination; 24 hours is a lower-protection alternative. | Practical balance for a small HR directory while requiring WAL and document versioning rather than relying on daily dumps. | Medium | Requires continuous WAL and document-version recoverability, alerts, and tested coordination. | Managed database backup/PITR storage, object version storage, requests, transfer and recovery costs. | **Pending.** Business/data owner must approve acceptable loss for both data types. |
| RTO | **Propose 4 hours** to verified authorized service; 8 or 24 hours are lower-readiness alternatives. | Achievable target to design and test with managed services, provided recovery roles and access are prepared. | Medium | Requires on-call ownership, isolated capacity, usable keys/credentials, a runbook, and recurring drills. | Warm/standby capacity, provider support, staff coverage, restore throughput, and support tier. | **Pending.** Service owner/business approver must accept downtime and assign coverage. |
| Backup provider | Prefer the provider already adopted and approved by the company; if none exists, choose managed PostgreSQL plus that provider’s private object storage after evaluation. Do not select one from repository evidence. | Avoids duplicating identity, networking, billing, and operational skills; managed PITR is less operational work than self-managed PostgreSQL. | Low–Medium if provider/account exists; High if onboarding a new provider | Provider lock-in and recovery dependencies; a new account/region requires governance and operational onboarding. | Database instance, backup storage, object versions, transfer, support, logging, KMS, restore capacity. | **Pending.** Cloud/security/data-residency owners approve provider and service model. |
| Backup region | Prefer a separate failure domain/region from production **within approved data-residency boundaries**; same-region backup can be a lower-cost option but does not protect from regional loss. | Adds resilience while preserving a viable recovery location. | Medium | Cross-region recovery can increase latency, transfer cost, and complexity; residency may prohibit it. | Replication/transfer, duplicate storage, retrieval, and region-specific service availability. | **Pending.** Legal/compliance/security approve residency and geography. |
| Database retention | **Propose 35 days of PITR** with continuous WAL and daily provider base backups; evaluate separate weekly/monthly archive only if required. Options such as 14 or 90 days change cost and recovery window. | A month-plus recovery window provides time to discover corruption or accidental changes without defaulting to indefinite retention. | Low–Medium managed; High self-managed | Longer retention increases storage and may complicate privacy deletion/legal holds; short retention limits recovery. | Base-backup size, WAL volume, retention storage, cross-region copies, and long-term archive. | **Pending.** Data owner/compliance approve operational and archival retention separately. |
| Employee document retention | Keep a **separate decision** from database retention. Technically propose 90 days of recoverable object versions as an initial discussion point, then align with records/legal policy. Preserve replacement and soft-delete versions only for their separately approved periods. | Database records and file bytes have different lifecycle and privacy requirements; object versioning addresses overwrite/deletion recovery. | Medium | Versioning can retain data beyond intended deletion and needs lifecycle/legal-hold controls; larger object data growth than current 81-person scale suggests but must be measured. | Total file volume, version churn, retrieval, lifecycle, immutable retention, and cross-region storage. | **Pending.** HR/legal/compliance approve each category, including replacement and soft deletion. |
| Encryption/key ownership | Use provider-managed encryption by default if approved; use customer-managed KMS/HSM keys only where policy requires direct control. Name a key owner and backup/recovery custodian; document rotation and emergency access. | Provider-managed keys reduce operational burden while retaining encryption; customer-managed keys add control but can block recovery if mismanaged. | Low for provider-managed; Medium for customer-managed | Provider-managed reduces independent control; customer-managed creates rotation, permissions, availability, and break-glass responsibilities. | KMS/HSM requests, key storage, support, audit logs, and operational staffing. | **Pending.** Security owner approves model, owner, rotation, and recovery procedures. |
| Recovery responsibilities | Name incident initiator, business recovery approver, DB restore administrator, document-storage restore administrator, independent verifier, and service-resumption approver; separate approval/execution where feasible. | Clear ownership prevents unapproved restores and limits single-person error. | Low to define; Medium to operationalize and test | Requires on-call assignments, training, separation of duties, and coverage when staff are unavailable. | Staff/on-call coverage, training, and provider support plan. | **Pending.** Company leadership assigns named people/roles and escalation path. |

### Cost evaluation checklist

Request estimates from each candidate using actual company sizing and provider calculators; no price is assumed here. Include:

- PostgreSQL compute/storage, high availability if selected, base backups, PITR/WAL retention, and cross-region copies.
- Document bytes and versions, request volume, lifecycle transitions, retrieval/restore, and cross-region transfer.
- Encryption key operations, logging/monitoring ingestion, alerts, provider support, and compliance options.
- Isolated recovery database/storage capacity and the cost to keep it available during a drill or incident.
- Staff time and operational support for self-managed PostgreSQL versus managed service.

## 4. Outstanding company approvals and gate

The Phase 1 document [BACKUP_DISASTER_RECOVERY_REQUIREMENTS.md](./BACKUP_DISASTER_RECOVERY_REQUIREMENTS.md) records approval of the **planning baseline only**. Its operational decision register must be filled and approved before implementation.

Required approvals include:

1. RPO and RTO that apply to both PostgreSQL and documents.
2. Provider/account, PostgreSQL service model, primary/secondary region, and data-residency acceptance.
3. Base-backup/PITR/WAL retention, document-version retention, replacement retention, soft-deleted file retention, and long-term archive requirements.
4. Encryption/key ownership, key rotation/recovery access, MFA, separation of duties, and secret-management platform.
5. Recovery role assignments, escalation coverage, and who can approve return to service.
6. Cost ceiling and operational support model.
7. Approval for any required application change, especially migration to object storage or coordinated writes.

**Phase 2 implementation is not authorized.** Do not create accounts/buckets, change services or volumes, activate backup/cleanup jobs, or change application code until these values are explicitly approved by the appropriate stakeholders.

## 5. Shortest practical implementation roadmap

Sequence below assumes a provider/account already exists and can satisfy approved residency and security controls. If not, provider onboarding is a prerequisite and may be the longest task.

| Order | Phase / task | Work and completion evidence | Complexity | Dependencies / parallelism | Code required? |
|---:|---|---|---|---|---|
| 0 | Approval and sizing | Complete decision register; identify data owners, file volume/growth, recovery region, cost ceiling, and recovery team. Record approvals. | Low–Medium | Prerequisite for all implementation. | No |
| 1 | Provider and recovery foundation (2A) | Provision approved account/project, private networking, managed PostgreSQL or protected self-managed host, private backup destination, separate recovery target, least-privilege roles, KMS/secrets, audit logging. Document access. | Medium managed; High self-managed | Requires step 0. Network, IAM, key, and service setup can run in parallel after provider/region approval. | No application code; infrastructure-as-code/configuration only |
| 2 | Database backups (2B) | Enable automated base backups and continuous WAL/PITR (managed), or configure pgBackRest/Barman and WAL archiving (self-managed). Configure approved retention, alert hooks, manifests, and backup integrity checks. | Low–Medium managed; High self-managed | Requires database and destination/permissions from step 1. Alert wiring can proceed in parallel with backup setup. | Usually no; external provider/IaC/scripts |
| 3 | Document protection (2C) | Choose private versioned object storage or protected volume snapshots; configure encryption, version retention, permissions, key preservation, checksum inventory, and recovery-point manifest. Plan/carry out data migration only after a separate implementation change approval. | Medium | Requires storage destination, keys, retention approval. Can proceed alongside database backup configuration after step 1. | No if volume snapshots suffice; contained code/storage-adapter work if moving bytes to object storage |
| 4 | Consistency and reconciliation | Define upload/write coordination, database timestamp/LSN and storage snapshot mapping, checksum validation, and report-only missing/orphan reference check. Keep destructive remediation disabled. | Medium | Needs DB and document backup metadata design from steps 2–3. Can design in parallel; end-to-end implementation depends on both. | Possibly small utility or upload journaling; schema change only if necessary and separately approved |
| 5 | Monitoring (2D) | Alert on backup failures/staleness, WAL gaps, integrity errors, storage capacity, permission/key failures, and recovery-destination health. Set owners/escalation and access-log review. | Low–Medium | Event sources depend on steps 1–3; alert routing and ownership can be prepared earlier. | No application code; provider monitoring/IaC/runbook |
| 6 | Isolated restore test (2E) | Restore PostgreSQL to an isolated database and files to isolated private storage; validate Flyway, tables/keys/FKs, employee-document relationships, storage keys, checksums, retention and audit rows, auth/download policy, and missing-file handling. Record measured RPO/RTO. | Medium | Requires steps 2–5 and test identities/synthetic files; cannot use production records beyond approved backup data without privacy authorization. | Tests/scripts may be required; no production code unless a confirmed defect/change is approved |
| 7 | Operational acceptance | Remediate drill findings, approve evidence, confirm cost/alerts/on-call, test break-glass access, and obtain service-resumption/go-live approval. | Low–Medium | Requires a successful step 6 and designated approvers. | No, except approved remediation |

**Safe parallel work:** after provider/region and IAM decisions, database backup setup and document storage protection can proceed in parallel, as can alert routing and recovery-runbook drafting. End-to-end consistency validation and restore drills depend on both backup streams. Provider selection, security approvals, and retention decisions are critical-path prerequisites.

## 6. Security considerations and identified risks

- **Potential runtime DB superuser:** Compose uses `POSTGRES_USER=employeehub` for database initialization and `DATABASE_USER=employeehub` for the application. This is a likely superuser runtime configuration under the official image initialization model. Use distinct least-privilege runtime, migration, and backup identities before any production Compose deployment. This is a repository-level risk, not a claim about a live database.
- **Secret handling:** `.env.example` provides placeholders and `.env` is Git-ignored; no production secrets manager, workload identity, or rotation setup is visible. Do not bake credentials into images or share a single `.env` with broad access.
- **Network/storage access:** Compose configuration does not show production network isolation, private object-store policy, provider endpoints, or backup destination. Verify all in the approved target infrastructure.
- **Encryption:** No repository-defined database backup, WAL, volume, or object backup encryption settings or key-management process were found.
- **Separation of failure domains:** Named Docker volumes alone share the host’s failure domain and are not an off-site or immutable backup.
- **Independent write paths:** document bytes and metadata are not committed atomically. Use versioned storage and reconciliation/write coordination.
- **Retention conflict:** backup retention, replacement history, soft-delete, and legal archive are distinct. Lifecycle cleanup must not remove data needed by backups, legal hold, or recovery. Automatic cleanup remains disabled.
- **Recovery credentials:** Restoration requires working database, storage, and encryption-key access. Test emergency access without exposing credentials or granting broad standing privileges.
- **Sensitive backup contents:** backups contain employee personal and document data. Restrict, audit, encrypt, and handle restores as sensitive data; isolated restore environments require private network and controlled access.

## 7. Testing and acceptance strategy

All testing that reads backup contents or restores data must occur in a separate isolated account/project or equivalent environment with separate database, storage, and credentials. Do not target production for drills. Use synthetic records for application-level exercises; if testing a real backup copy is required, obtain explicit privacy/security approval, isolate the copy, and apply production-equivalent controls.

### Automated/operational checks

- Backup completion freshness and expected backup chain; WAL continuity and recoverable point range.
- Manifest presence, encryption status, object versions, file counts, and checksums.
- Storage capacity and restore destination permissions.
- Reconciliation counts for active document/photo keys, missing objects, orphaned objects, and keys with duplicate/mismatched content.
- Flyway schema history and migration success flags after restore.
- PostgreSQL object/schema integrity: expected tables, PK/FK constraints, indexes, and permissions.
- Relationship checks: document owner, optional qualification owner, document status/access flags, replacement reference, retention deadline/status, and audit history.
- Authorized download of synthetic test documents and rejection of unauthorized requests, using existing application access rules.
- Missing-file behavior produces a controlled error and a reconciliation finding; no records/files are silently deleted.

### Drill cadence proposal (approval required)

Propose one full isolated database-plus-documents restore drill before go-live and at least quarterly thereafter, with a shorter automated integrity/restore-smoke test at a cadence supported by the provider. The company must approve cadence and assign an owner. Re-run after major PostgreSQL, storage, encryption, migration, or provider changes.

Every drill record should capture backup identifiers, recovery point, selected document versions, start/end time, measured data-loss interval, elapsed RTO, checksums, mismatches, Flyway results, access-control checks, approver, and remediation actions.

## 8. Recovery runbook outline

1. **Declare and scope:** incident commander records incident, impacted systems, suspected corruption/deletion, and business impact. Obtain business/data approval for recovery point.
2. **Protect:** restrict writes/access as appropriate; preserve logs and evidence. Do not run document cleanup. Confirm recovery environment is isolated from production.
3. **Select recovery point:** identify latest clean database base backup plus WAL target; identify matching document snapshot/object versions using the manifest. Record expected RPO.
4. **Restore PostgreSQL:** restore to isolated target using approved recovery identity. Confirm service health, schema, Flyway history, ownership, permissions, and PostgreSQL version/extensions.
5. **Restore documents:** restore private files/versions and permissions into isolated storage. Validate encryption/decryption, inventory, and checksums.
6. **Reconcile:** compare active storage keys and photo keys to objects; check employee/document/qualification references, replacement-retention rows, soft-deleted records, and audit history. Report missing/orphan objects; do not delete or repair records without approval.
7. **Application verification:** point a test application instance only at the isolated database and storage. Use synthetic credentials and permitted/denied access tests; verify documents are not publicly reachable.
8. **Acceptance:** data verifier signs off integrity; incident/business approver confirms target and acceptable data loss; service owner authorizes any production cutover separately.
9. **Return to service:** follow provider-specific cutover/failback plan, re-enable writes only after authorization, monitor errors and alerts, and preserve the incident/recovery evidence.
10. **Review:** record measured RPO/RTO, gaps, access events, and remediation owners. Keep cleanup disabled unless separately approved.

## 9. Production go-live checklist

- [ ] Operational decision register approved: RPO, RTO, provider, region, all retention classes, key ownership, recovery roles, and cost limit.
- [ ] Production PostgreSQL version/service and extension compatibility documented; target PostgreSQL is not inferred from Compose.
- [ ] Runtime DB role is least-privilege and separate from migration/backup identities.
- [ ] Database base backup and continuous WAL/PITR are enabled with approved retention and confirmed recovery range.
- [ ] Private document storage has approved encryption, versioning/snapshot, access policy, retention, and recoverability.
- [ ] Database and document recovery-point manifest/consistency procedure is operational.
- [ ] Checksums and missing/orphan storage-key reconciliation are verified; destructive reconciliation is disabled.
- [ ] Backup destinations are off-host and in approved failure domains/regions with residency acceptance.
- [ ] Key lifecycle, emergency decrypt/restore access, MFA, separation of duties, and audit logging are tested.
- [ ] Backup/WAL/storage alerts route to named owners with escalation and acknowledgement procedure.
- [ ] Full isolated restore drill passed for PostgreSQL and documents; actual RPO/RTO measured against approved targets.
- [ ] Flyway history, employee-document relationships, replacement history, soft-delete state, audit history, and access controls verified after restore.
- [ ] Recovery runbook, service-resumption approval path, and provider support contacts are available to responders.
- [ ] Automatic document cleanup remains disabled unless separately approved; backup and legal-retention interactions have been reviewed.
- [ ] Company approves production readiness separately; this plan alone does not authorize deployment.

## 10. Files inspected and plan changes

### Inspected

- [docker-compose.yml](./docker-compose.yml)
- [application.yml](./backend/src/main/resources/application.yml)
- [application-postgres-test.yml](./backend/src/main/resources/application-postgres-test.yml)
- [.env.example](./.env.example)
- [.gitignore](./.gitignore)
- [README.md](./README.md)
- [DocumentStorageService.java](./backend/src/main/java/com/employeehub/document/DocumentStorageService.java)
- [DocumentController.java](./backend/src/main/java/com/employeehub/document/DocumentController.java)
- [DocumentRetentionService.java](./backend/src/main/java/com/employeehub/document/DocumentRetentionService.java)
- [ReplacedDocumentFile.java](./backend/src/main/java/com/employeehub/document/ReplacedDocumentFile.java)
- [V1__initial_schema.sql](./backend/src/main/resources/db/migration/V1__initial_schema.sql)
- [V2__link_documents_to_qualifications.sql](./backend/src/main/resources/db/migration/V2__link_documents_to_qualifications.sql)
- [V3__add_departments.sql](./backend/src/main/resources/db/migration/V3__add_departments.sql)
- [V4__add_department_activation.sql](./backend/src/main/resources/db/migration/V4__add_department_activation.sql)
- [V5__retain_replaced_document_files.sql](./backend/src/main/resources/db/migration/V5__retain_replaced_document_files.sql)
- Repository search for backup tools, cloud-provider references, deployment/infra files, and backup configuration.

### Created or modified

- Created `BACKUP_DISASTER_RECOVERY_IMPLEMENTATION_PLAN.md`.
- No other file was modified by this planning task.

## Final status

- **Recommended fastest safe architecture:** approved-provider managed PostgreSQL with continuous PITR/WAL and private encrypted, versioned object storage, plus an external recovery manifest, alerts, and isolated combined restore tests.
- **Company approvals still required:** RPO, RTO, provider, region/data residency, database/WAL retention, document/replacement/soft-delete retention, encryption/key ownership, recovery responsibilities, budget, and any object-storage/application change.
- **Implementation sequence:** approvals → infrastructure/IAM/secrets/network → database backups and document versioning in parallel → consistency/reconciliation and alerts → isolated end-to-end restore → measured acceptance.
- **No implementation or infrastructure changes occurred.** No database was contacted or changed; no backups/jobs/accounts/storage were created; no containers or volumes were modified; no employee data was used; and automatic document cleanup was not enabled.

**Stop condition:** Wait for explicit company approval of all operational decisions and separate authorization before implementing any Phase 2 item.
