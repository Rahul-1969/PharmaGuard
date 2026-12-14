# Testing and Verification

This document summarizes the automated test suites and live integration verifications executed across the PharmaGuard backend, Hyperledger Fabric chaincode, PostgreSQL database, and React frontend.

## Automated Test Suites

### Backend (`backend/` — Maven `.\run-backend.cmd test`)
`75/75` unit/mocked-integration tests passing (`0` failures, `0` errors) across 10 standard test classes, plus `3` opt-in PostgreSQL concurrency tests in `OtpServicePostgresIntegrationTest` (skipped when `PHARMAGUARD_OTP_PG_URL` is unset; `3/3` passing when pointed at an isolated disposable PostgreSQL 16 database):
- `AuthorityRecallWorkflowTest` (`6` tests): Downstream `AUTHORITY` recall/block with atomic preconditions, disabled user and unapproved organization rejection, non-`AUTHORITY` role denial, terminal-state rejection/`409` precondition & MVCC mapping, blank/oversized `reviewNotes` validation (`400`), `lastKnownState` sync behavior, and prevention of general state overrides.
- `AuthServiceAndOtpTest` (`10` tests): Supply-chain 2FA login, consumer vs supply-chain account-type separation, previous OTP invalidation on reissue, atomic `verifyOtp` consumption & `InvalidOtpException` no-rollback persistence, SMTP failure OTP invalidation, rate limiting, and failure modes.
- `AuthWebSecurityTests` (`7` tests): Security filter chain, JWT authentication entry points, role access guards, disabled/deleted user JWT rejection, public `/api/health` & `/api/public/verify/**` DB-lookup-free access, `POST /api/admin/authority` validation/normalization/conflicts, and self-disable protection.
- `BackendApplicationTests` (`1` test): Spring application context bootstrap.
- `ChaincodeControllerAndExceptionTest` (`6` tests): Controller request validation, failed-commit non-persistence & post-commit DB sync failure surfacing in `manufacturer_packages`, `testVerifyPackage` caller-derived `verifyingParty`, and Fabric/validation exception mapping (`400`/`404`/`409`/`503`).
- `ConfigHygieneAndCorsTest` (`3` tests): Base/`prod`/`local` YAML isolation, dynamic CORS origin parsing, and `.env.example` template hygiene.
- `OrganizationRegistrationAndApprovalTest` (`9` tests): Input normalization, case/whitespace-insensitive org-name conflict rejection, username/org-name collision guards, and admin approval transitions.
- `OtpServicePostgresIntegrationTest` (`3` opt-in tests, gated by `PHARMAGUARD_OTP_PG_URL`): Verifies real PostgreSQL `PESSIMISTIC_WRITE` (`for no key update`) row-lock serialization across concurrent threads, `@Transactional(noRollbackFor = ...)` `attempt_count` persistence, prior-OTP invalidation on reissue, and SMTP-failure consumption against a disposable `postgres:16-alpine` database.
- `PackageOwnershipAuthorizationTest` (`24` tests): Approved organization ownership enforcement, supply-chain hop rules, role-to-transition permissions, `RETURNED -> AVAILABLE` restriction, fail-closed `isDateExpired`, query/verify authorization, and ambiguity filtering.
- `PharmaGuardChaincodeServiceTest` (`5` tests): Synchronous `transaction.submit()` behavior, `VALID` commits, `MVCC_READ_CONFLICT` / `PHANTOM_READ_CONFLICT` error propagation, and 4-argument `updatePackageState` submission.
- `ReportControllerAdminTest` (`4` tests): `ESCALATED_TO_AUTHORITY` status transition validation, invalid legacy status rejection, role-protected report photo streaming, `X-Forwarded-For` trusted-proxy validation, `ConsumerReportService` transition guards & photo cleanup, and manufacturer `reporterContact` redaction.

### Chaincode (`blockchain/chaincode/pharmaguard-contract/` — Gradle `.\gradlew.bat test --rerun-tasks --console=plain`)
`22/22` tests passing in `PharmaGuardContractSecurityTest`:
- Valid package creation, immutable field preservation, and date/blank-input validation.
- Deterministic ledger-timestamp expiry checks (no wall-clock fallback).
- 4-argument `updatePackageState` expected owner and expected state preconditions (`STALE_OWNER_PRECONDITION`, `STALE_STATE_PRECONDITION`), downstream custody recall/block, and terminal state locks (`RECALLED`, `BLOCKED`, `EXPIRED`).
- Transfer guards (`wrongExpectedCurrentOwner`, self-transfer, non-existent package, terminal/post-sale transfer rejection) and `verifyPackage` recall-flag detection.

### Frontend (`frontend/` — Vite & Oxlint)
- `npm run build` (`tsc -b && vite build`): Passes (`86 modules transformed`).
- `npm run lint` (`oxlint`): Passes with `0` errors (`7` non-blocking structural/React-Compiler warnings).

---

## Live Integration & Runtime Verification Summary

1. **Consumer & Supply-Chain Authentication:** Verified real SMTP OTP delivery, single-use OTP consumption, attempt limits, rate limiting (`3/10min`), passwordless consumer verification isolation, and supply-chain 2FA across all roles.
2. **End-to-End Supply-Chain Lifecycle & Security Matrix:** Verified live against PostgreSQL + Hyperledger Fabric (`pharmaguard` v1.1 sequence 2 on `pharmaguard-channel`) across package creation, `REGISTERED -> MANUFACTURED -> DISPATCHED -> RECEIVED -> AVAILABLE -> SOLD` transitions, authorized cross-org custody transfers, unauthorized transfer rejection (`403`), stale owner/state precondition rejection (`409`), terminal/post-sale transfer blocks, and PostgreSQL consistency when duplicate commits fail *(duplicate-commit consistency check verified in a separate session, not re-run in the final audit)*.
3. **AUTHORITY Regulatory Recall/Block Workflow:** Verified live ledger commits for downstream `RECALLED` and `BLOCKED` transitions by `AUTHORITY`, rejection of downstream manufacturer recall (`403`), and terminal-lock enforcement (`400`) *(verified in a separate session, not re-run in the final audit)*.
4. **Browser UI & Runtime Configuration:** Verified login/2FA, route guards, and logout behavior in headless/headed Chromium, as well as live `/actuator/health` (`200 UP` with PostgreSQL `isValid()`) and dynamic CORS origin enforcement under the `local` profile *(CORS and health checks verified in a separate session, not re-run in the final audit)*.

---

## Code-Inspection-Only Items
- The 10-minute OTP expiration window was verified via source inspection rather than waiting out a real 10-minute timer end-to-end.
