# PharmaGuard - Project Status

## Current Status Overview
PharmaGuard has completed Phases 1-4 plus post-Phase-4 hardening (Fixes A/A3/B/B3, Phases 1B-1B.3.4, chaincode v1.1 sequence 2, `AUTHORITY` recall/block controls, and profile/CORS configuration hygiene). Remaining UI styling alignment, known limitations, and verification summaries are documented in [KNOWN_BUGS_AND_LIMITATIONS.md](KNOWN_BUGS_AND_LIMITATIONS.md) and [TESTING_AND_VERIFICATION.md](TESTING_AND_VERIFICATION.md).

## Phase 1–4 Status

| Phase | Purpose | Implemented Functionality | Verification Status | Known Limitations | Current Status |
|---|---|---|---|---|---|
| **Phase 1** | Consumer OTP + Scan History | Email-based passwordless OTP flow for consumers. Authentication token issuing. Logging and retrieval of consumer scan history (`consumer_scan_history` table). | Verified ✅ | Uses real SMTP OTP delivery (`EmailServiceImpl`). | Complete |
| **Phase 2** | Supply-chain 2FA + Organization Approval | Registration of Organizations. Username/password + OTP 2FA for supply chain roles. Admin approval workflow (`PENDING_APPROVAL` -> `APPROVED`). | Verified ✅ | N/A | Complete |
| **Phase 3** | Anomaly Detection | Execution of logic during consumer scanning to flag packages. Generates flags like `PROVENANCE_MISMATCH`, `EXPIRED_BUT_SOLD`. Supports consumer report submissions with photo uploads. | Verified ✅ | Anomalies are calculated at scan-time dynamically, rather than triggered by chaincode events. | Complete |
| **Phase 4** | Manufacturer Dashboard + Complaint Visibility + Authority Escalation | Manufacturer dashboard for package/report listing. `lastKnownState` off-chain index decoupling. Admin escalation of reports to the `AUTHORITY` role. Authority dashboard for adding review notes. | Verified ✅ | Manufacturer dashboard list data is stale (cached index) until actively queried via detailed Fabric view. | Complete |
| **Phase 1B–1B.3.4 & Hardening** | Ownership Authorization, TOCTOU, Normalized DB Uniqueness & Authority Recall | Ledger-verified org ownership & role-to-transition guards (`PackageAuthorizationService`), 4-arg `updatePackageState`, synchronous `transaction.submit()`, normalized DB unique index `uk_organization_org_name_normalized`, `AUTHORITY` recall/block endpoints, and chaincode v1.1 (seq 2). | Verified ✅ | Single shared `Org1MSP` gateway identity. | Complete |

## Verified Capabilities
- End-to-end consumer authentication and package verification.
- Complete organization registration, approval, and RBAC locking.
- Off-chain DB caching synchronized adequately for manufacturer dashboards.
- Secure complaint/report filing by consumers and visibility isolation for owning manufacturers.
- Role-specific Authority escalations ensuring sensitive reports reach regulatory oversight.
- End-to-end supply chain lifecycle verification with real SMTP 2FA, ownership guards, `AUTHORITY` recall/block workflow, and chaincode `pharmaguard` v1.1 (seq 2).

## Known Limitations / Deferred Issues
1. **Background Index Synchronization**: The `manufacturer_packages` table acts as a cache of the Fabric state. There is currently no event listener (e.g. Fabric block listener) automatically updating this index. It only updates when the backend explicitly writes to it during a transaction originating from the backend itself.
2. **Spring Security `/error` & JSON `403` Handling**: `SecurityConfig` configures an explicit JSON `AccessDeniedHandler` (`403`) and permits `/error`, while custom endpoints outside `@ControllerAdvice` exception paths still rely on Spring Boot's error contract.
3. **Legacy Fixture Packages & Single Gateway Identity**: Pre-1B packages with non-canonical owners cannot be modified by non-admin users, and Fabric still connects via a single `Org1MSP` admin identity while Spring Security enforces per-organization ownership.
4. **Photo Storage**: Consumer report photos are currently stored on the local file system (`uploads/reports`). A production deployment would require an object store (e.g., AWS S3).
5. **No Chemical Proof**: The system validates digital identity and tracks ledger provenance, but it cannot cryptographically guarantee the physical contents of a bottle match the digital token without tamper-evident IoT hardware, which is out of scope.

## Remaining Non-Development Tasks
- CI/CD pipeline establishment.
- Cloud deployment of the Fabric network (migrating from `test-network`).
- Transitioning local PostgreSQL and SMTP to managed cloud services.
- Extensive user acceptance testing (UAT) with mock supply-chain actors.
