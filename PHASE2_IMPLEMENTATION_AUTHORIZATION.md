# EmployeeHub Phase 2 Implementation Authorization

**Purpose:** Approval preparation only  
**Planning baseline:** Phase 1 requirements documentation approved as a planning baseline  
**Operational approvals:** Pending  
**Phase 2 implementation authorization:** **NOT AUTHORIZED**  
**Prepared:** 2026-11-26

This checklist is based on [BACKUP_DISASTER_RECOVERY_REQUIREMENTS.md](./BACKUP_DISASTER_RECOVERY_REQUIREMENTS.md) and [BACKUP_DISASTER_RECOVERY_IMPLEMENTATION_PLAN.md](./BACKUP_DISASTER_RECOVERY_IMPLEMENTATION_PLAN.md). The implementation plan contains technical recommendations only. No pending recommendation is treated as approved here. No names, approval dates, operational values, or prices were supplied by the reviewed documents.

## 1. Approval summary

| Approval category | Current documented status |
|---|---|
| Phase 1 planning baseline | Approved for planning/documentation only |
| RPO and RTO | Pending company approval |
| Backup provider and region | Pending; no provider or production region is selected |
| Backup and document retention policies | Pending company and policy review |
| Encryption/key ownership and recovery access | Pending security approval |
| Recovery roles and escalation coverage | Pending assignment |
| Cost ceiling and infrastructure prerequisites | Not confirmed |
| Phase 2 implementation | **Not authorized** |
| Production changes or deployment | **Not authorized** |

The recommendations in the implementation plan—such as 15-minute RPO, 4-hour RTO, managed PostgreSQL, 35-day database PITR, and versioned private object storage—are technical proposals only. None is documented as company-approved.

## 2. Outstanding operational decisions

“Not approved” means no explicit approval was found in the two reviewed documents. Every field remains pending until approved by an authorized stakeholder.

| Decision | Options/recommendations documented | Explicitly approved value | Approver name/role | Approval date | Approval status |
|---|---|---|---|---|---|
| RPO | Options: 5 minutes, 15 minutes, or 24 hours. Plan recommends 15 minutes as a proposal for both database and documents. | None recorded | None recorded | None recorded | **PENDING** |
| RTO | Options: 4, 8, or 24 hours. Plan recommends 4 hours as a proposal. | None recorded | None recorded | None recorded | **PENDING** |
| Backup provider/service model | AWS, Azure, Google Cloud, or self-managed PostgreSQL plus compatible object storage. No provider found or selected. | None recorded | None recorded | None recorded | **PENDING** |
| Backup region / data residency | Same-region, separate region in same geography, or cross-geography if residency permits. No region selected. | None recorded | None recorded | None recorded | **PENDING** |
| Database base-backup/WAL/PITR retention | Requirements document requests separate base backup, WAL/PITR, and archive retention decisions. Plan proposes 35-day PITR for discussion only. | None recorded | None recorded | None recorded | **PENDING** |
| Employee document backup/version retention | Requirements document treats this separately from database backup retention. Plan’s 90-day version retention is a proposal only. | None recorded | None recorded | None recorded | **PENDING** |
| Replacement history retention | Current application default is 90 days; this is not approval of a company retention policy. | None recorded | None recorded | None recorded | **PENDING** |
| Soft-deleted document retention | No approved permanent-deletion schedule or legal-hold policy recorded. | None recorded | None recorded | None recorded | **PENDING** |
| Long-term archive | Need, duration, access, and legal/compliance obligations not recorded as approved. | None recorded | None recorded | None recorded | **PENDING** |
| Encryption and key ownership | Provider-managed or customer-managed keys are proposed options; owner, rotation, and break-glass recovery need approval. | None recorded | None recorded | None recorded | **PENDING** |
| Recovery responsibilities | Roles are listed in the requirements document but no named people/on-call groups are assigned. | None recorded | None recorded | None recorded | **PENDING** |
| Alert ownership / drill cadence | Plan proposes alert routing and a pre-go-live plus quarterly restore drill; no owner or cadence has been approved. | None recorded | None recorded | None recorded | **PENDING** |
| Budget/cost ceiling | No actual prices, quote, or approved budget appears in the documents. | None recorded | None recorded | None recorded | **PENDING** |

## 3. Provider, region, prerequisites, and cost confirmation

### Provider and region

- **Selected provider:** None documented.
- **Selected region:** None documented.
- **Production host/service:** Not verified by the reviewed documents.
- **Provider approval:** Pending; the Phase 1 planning-baseline approval did not choose or provision a provider.

Provider options in the plan are AWS managed PostgreSQL plus private S3, Azure Database for PostgreSQL plus private Blob Storage, Google Cloud SQL plus private Cloud Storage, or self-managed PostgreSQL using an established backup tool and compatible private object storage. These are comparison candidates, not selections.

### Infrastructure prerequisites to confirm

Before provisioning, the company should confirm:

- An approved cloud account/project, billing owner, support plan, identity provider, and infrastructure owner.
- Data-residency and geographic separation requirements.
- A production PostgreSQL service/version and private networking model.
- Separate backup destination/account/project and isolated restore environment.
- IAM roles for database runtime, migrations, backup writing, restore, storage, and key administration.
- Approved secret manager/workload identity and emergency recovery access.
- Storage capacity, recovery throughput, backup immutability/versioning, and provider limits.
- Named operational owners and alert coverage.

No prerequisite is confirmed by the repository or approval baseline. Provisioning is not authorized by this checklist.

### Cost factors requiring confirmation

No actual prices have been supplied or estimated in the approved documents. Obtain provider quotes/calculator outputs and company approval for:

- PostgreSQL compute, storage, availability configuration, base backup/PITR/WAL retention.
- Document bytes, object versions, requests, retrieval, lifecycle, and cross-region transfer.
- Backup destination, immutable retention, monitoring/logging, encryption-key operations, and support plans.
- Isolated recovery capacity and restore-related network/storage charges.
- Staff and support costs for managed versus self-managed operation.

## 4. Small, independently testable implementation tasks

These are proposed work packages, not authorization to execute them. Each needs its own defined scope, owner, acceptance evidence, and any production approval indicated below.

| ID | Work package | Small testable deliverables / acceptance evidence | Dependencies | Production authorization |
|---|---|---|---|---|
| A1 | Provider and account selection | Provider/service model, region, residency, billing owner, support, and failure-domain decisions recorded and approved. | Operational decision approvals | Company approval required before creating accounts/resources. |
| A2 | Backup destination design | Private destination design with versioning/immutability, access boundary, encryption, and restore target documented. | A1; approved retention and key model | Separate infrastructure authorization required before provisioning. |
| A3 | Network and identities | Private connectivity and least-privilege runtime, migration, backup-writer, restore, and key-admin identities defined; access review evidence. | A1/A2; security approvals | Separate security/network/IAM authorization required. |
| A4 | Secrets and encryption | Approved key ownership, rotation/recovery process, secret manager/workload identity, and tested break-glass path. | A1/A3; security approval | Separate security/key authorization required. |
| B1 | PostgreSQL base backups | Configure provider-managed or approved-tool base backups; confirm schedule, retention, encryption, and job status. | A1–A4; database service selected | Production database/backup authorization required. |
| B2 | WAL/PITR | Enable continuous WAL archiving/PITR; verify recoverable time range, continuity, alert events, and isolated point-in-time restore. | B1; approved RPO and database retention | Production database configuration authorization required. |
| B3 | Database integrity verification | Validate backup chain/manifests and periodic test restore of Flyway history, schema objects, permissions, and indexes in isolation. | B1/B2; isolated DB target | Restore of production backups requires separate data/privacy authorization, even into isolation. |
| C1 | Private document backup | Protect the existing private upload volume or use approved private object storage; preserve UUID keys, permissions, encryption, versions, and checksums. | A1–A4; approved document retention | Production storage access/migration requires separate authorization. |
| C2 | Database/file recovery-point mapping | Establish manifest or equivalent mapping between DB timestamp/LSN and document snapshot/version; define safe handling of concurrent uploads/replacements. | B2 and C1 | Production write pause or storage changes require separate authorization. |
| C3 | Document reconciliation | In isolated tests, report database references with missing files and unreferenced files; verify checksums and relationships. Default behavior must be report-only. | B3 and C1/C2 | Any production scan requires separate privacy/access approval; deletion/repair always requires separate approval. |
| D1 | Backup alerts | Alert on job failure/staleness, WAL gaps, integrity errors, key/access failures, and destination health; route to named owners. | Provider selected; A3/A4; B/C telemetry | Production notification destinations and monitoring access require approval. |
| D2 | Capacity and access monitoring | Configure storage capacity/growth alarms and audit access to backups, restores, keys, and retention controls. | A2/A3; D1 | Production monitoring/logging configuration requires separate authorization. |
| E1 | Isolated DB restore drill | Restore approved backup into isolated database; verify target identity, Flyway history, schema/keys/FKs/indexes, and database permissions. | B1–B3; isolated recovery environment | Separate authorization to read/use production backup contents, even if restore target is isolated. |
| E2 | Isolated document restore drill | Restore documents into isolated private storage; validate key resolution, permissions, checksums, and version/retention availability. | C1/C2; isolated storage | Separate authorization to copy production document backup contents is required. |
| E3 | Combined application recovery test | With isolated DB and storage only, verify employee-document and qualification relationships, replacement/soft-delete records, audit history, and authorized/denied document downloads. Measure achieved RPO/RTO. | E1/E2; synthetic test credentials and approved test scope | Separate approval for any backup data containing personal information; no production cutover. |
| E4 | Operational acceptance | Review drill evidence, exceptions, measured objectives, cost, alerts, runbooks, owners, and remediation closure. | E1–E3; named approvers | Company approval required; production go-live authorization is separate. |

### Parallel work

After provider, region, and security decisions are approved, A2–A4 can be coordinated in parallel. Database work B1/B2 and document work C1 can then proceed in parallel under their separate production authorizations. Monitoring requirements and runbook drafting can be prepared in parallel, but production alerts depend on provider resources. Consistency mapping and combined restore testing depend on both backup paths. No restore drill should use production backup contents until the separate data-use/restore approval is granted.

## 5. Separate production authorizations

The following actions are **not** authorized by approval of the Phase 1 planning baseline or by this checklist:

- Creating or changing cloud accounts/projects, regions, databases, buckets, storage, networks, IAM roles, keys, or billing resources.
- Changing production PostgreSQL settings, roles, backup retention, WAL archiving, or database service.
- Reading/copying production database backups or employee documents into a recovery environment.
- Changing application storage backend, migrating files, changing runtime credentials, or modifying source/configuration.
- Creating or enabling production backup schedules, alert routes, or lifecycle policies.
- Deleting or repairing production records/files, changing document-retention rules, or enabling automatic document cleanup.
- Restoring a production backup to any environment or cutting over/failing back production.
- Deploying application or infrastructure changes.

Each needs a scoped change request identifying approver, environment, data, rollback, test evidence, and access window. A production restore/cutover requires an incident/recovery decision and explicit business authorization at the time.

## 6. Rollback and recovery strategy

### Implementation rollback

1. Make infrastructure changes through versioned, reviewed configuration with a documented prior state.
2. Before enabling a new backup destination, retain existing database and upload-volume configuration; do not remove or reformat existing volumes.
3. Test backup tooling, credentials, lifecycle, and encryption against isolated resources first.
4. If backup configuration fails, disable only the newly introduced schedule/configuration under an approved change; preserve all source data and existing recovery points. Never use destructive volume replacement as rollback.
5. If a storage-backend migration is later approved, use a staged copy and checksum/key reconciliation. Preserve the original storage unchanged until acceptance and a separately approved retirement plan.

### Disaster recovery

1. Incident commander declares the event; business/data approver selects and approves the recovery point.
2. Recover PostgreSQL base backup plus WAL/PITR into an isolated recovery target.
3. Restore compatible private document snapshot/object versions into isolated private storage.
4. Validate Flyway history, schema, permissions, employee-document/qualification relationships, storage keys, checksums, replaced-document retention, soft-deleted metadata, and audit history.
5. Run application-level authorized/denied synthetic tests against the isolated recovery environment. Report missing/orphaned files; do not silently delete or modify records.
6. Measure actual data-loss window and recovery duration against approved RPO/RTO. Obtain verifier and business sign-off before any production cutover.
7. Production cutover/failback requires a separate incident/change authorization, explicit write-stop/switchover plan, and a fresh verified recovery point.

Automatic document cleanup remains disabled throughout implementation tests and recovery drills unless separately authorized in a future change.

## 7. Final authorization checklist

| Gate | Required evidence | Status |
|---|---|---|
| Phase 1 planning baseline approval | Explicitly recorded planning-baseline approval | **APPROVED — planning only** |
| RPO approved | Value, approver, date, and database/document scope recorded | **PENDING** |
| RTO approved | Value, approver, date, and service scope recorded | **PENDING** |
| Provider and service model approved | Provider/account, managed or self-managed model, and owner recorded | **PENDING** |
| Region/data residency approved | Primary/secondary region and residency sign-off recorded | **PENDING** |
| Database/WAL retention approved | Base backup, WAL/PITR, archive windows, and legal requirements recorded | **PENDING** |
| Document/soft-delete/replacement retention approved | Separate values and legal/records sign-off recorded | **PENDING** |
| Encryption/key ownership approved | Key model, owner, rotation, break-glass recovery, and access controls recorded | **PENDING** |
| Recovery responsibilities assigned | Named roles/on-call, escalation, verifier, and service-resumption approver recorded | **PENDING** |
| Infrastructure prerequisites confirmed | Account, network, identities, isolated restore capacity, and operational owner verified | **PENDING** |
| Cost estimate and ceiling approved | Provider estimate and company budget approval recorded | **PENDING** |
| Separate Phase 2 implementation authorization | Scoped authorization covering approved environments/tasks | **NOT GRANTED** |
| Production-change authorization | Separate change approval for any production resource/data/configuration action | **NOT GRANTED** |

### Decision

**Is Phase 2 authorized to begin? NO.** The planning baseline is approved, but all operational decisions remain pending, prerequisites and costs are unconfirmed, and no Phase 2 implementation authorization is recorded.

**Required next action:** Appropriate company stakeholders must complete and approve the operational decision register in [BACKUP_DISASTER_RECOVERY_REQUIREMENTS.md](./BACKUP_DISASTER_RECOVERY_REQUIREMENTS.md), confirm prerequisites and costs, and then issue a separate, scoped Phase 2 implementation authorization. Approval must not be inferred from this checklist.

**This document is for review only. Stop here pending explicit authorization.**
