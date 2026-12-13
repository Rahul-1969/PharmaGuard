# Testing and Verification

This document summarizes the automated test suites and live integration verifications executed across the PharmaGuard backend, Hyperledger Fabric chaincode, PostgreSQL database, and React frontend.

## Automated Test Suites

### Backend (`backend/` — Maven `.\run-backend.cmd test`)
`64/64` tests passing (`0` failures, `0` errors, `0` skipped) across 10 test classes:
- `AuthorityRecallWorkflowTest` (`5` tests): Downstream `AUTHORITY` recall/block with atomic preconditions, disabled user and unapproved organization rejection, non-`AUTHORITY` role denial, terminal-state rejection/`409` precondition & MVCC mapping, and prevention of general state overrides.
- `AuthServiceAndOtpTest` (`7` tests): Supply-chain 2FA login, OTP verification, rate limiting, and failure modes.
- `AuthWebSecurityTests` (`4` tests): Security filter chain, JWT authentication entry points, and role access guards.
- `BackendApplicationTests` (`1` test): Spring application context bootstrap.
- `ChaincodeControllerAndExceptionTest` (`6` tests): Controller request validation, failed-commit non-persistence in `manufacturer_packages`, and Fabric exception mapping (`400`/`404`/`409`).
- `ConfigHygieneAndCorsTest` (`3` tests): Base/`prod`/`local` YAML isolation, dynamic CORS origin parsing, and `.env.example` template hygiene.
- `OrganizationRegistrationAndApprovalTest` (`9` tests): Input normalization, case/whitespace-insensitive org-name conflict rejection, username/org-name collision guards, and admin approval transitions.
- `PackageOwnershipAuthorizationTest` (`22` tests): Approved organization ownership enforcement, supply-chain hop rules, role-to-transition permissions, `RETURNED -> AVAILABLE` restriction, and ambiguity filtering.
- `PharmaGuardChaincodeServiceTest` (`5` tests): Synchronous `transaction.submit()` behavior, `VALID` commits, `MVCC_READ_CONFLICT` / `PHANTOM_READ_CONFLICT` error propagation, and 4-argument `updatePackageState` submission.
- `ReportControllerAdminTest` (`2` tests): `ESCALATED_TO_AUTHORITY` status transition validation, invalid legacy status rejection, and role-protected report photo streaming.

### Chaincode (`blockchain/chaincode/pharmaguard-contract/` — Gradle `.\gradlew.bat test --rerun-tasks`)
`20/20` tests passing in `PharmaGuardContractSecurityTest`:
- Valid package creation, immutable field preservation, and date/blank-input validation.
- Deterministic ledger-timestamp expiry checks (no wall-clock fallback).
- 4-argument `updatePackageState` expected owner and expected state preconditions (`STALE_OWNER_PRECONDITION`, `STALE_STATE_PRECONDITION`), including downstream custody recall/block and terminal state locks (`RECALLED`, `BLOCKED`, `EXPIRED`).
- Transfer guards (`wrongExpectedCurrentOwner`, self-transfer, non-existent package, terminal/post-sale transfer rejection) and `verifyPackage` recall-flag detection.

### Frontend (`frontend/` — Vite & Oxlint)
- `npm run build` (`tsc -b && vite build`): Passes (`86 modules transformed`).
- `npm run lint` (`oxlint`): Passes with `0` errors (`12` non-blocking warnings).

---

## Live Integration & Runtime Verification Summary

1. **Consumer & Supply-Chain Authentication:** Verified real SMTP OTP delivery, single-use OTP consumption, attempt limits, rate limiting (`3/10min`), passwordless consumer verification isolation, and supply-chain 2FA across all roles.
2. **End-to-End Supply-Chain Lifecycle & Security Matrix:** Verified live against PostgreSQL + Hyperledger Fabric (`pharmaguard` v1.1 sequence 2 on `pharmaguard-channel`) across package creation, `REGISTERED -> MANUFACTURED -> DISPATCHED -> RECEIVED -> AVAILABLE -> SOLD` transitions, authorized cross-org custody transfers, unauthorized transfer rejection (`403`), stale owner/state precondition rejection (`409`), terminal/post-sale transfer blocks, and PostgreSQL consistency when duplicate commits fail *(duplicate-commit consistency check verified in a separate session, not re-run in the final audit)*.
3. **AUTHORITY Regulatory Recall/Block Workflow:** Verified live ledger commits for downstream `RECALLED` and `BLOCKED` transitions by `AUTHORITY`, rejection of downstream manufacturer recall (`403`), and terminal-lock enforcement (`400`) *(verified in a separate session, not re-run in the final audit)*.
4. **Browser UI & Runtime Configuration:** Verified login/2FA, route guards, and logout behavior in headless/headed Chromium, as well as live `/actuator/health` (`200 UP` with PostgreSQL `isValid()`) and dynamic CORS origin enforcement under the `local` profile *(CORS and health checks verified in a separate session, not re-run in the final audit)*.

---

## Code-Inspection-Only Items
- The 10-minute OTP expiration window was verified via source inspection rather than waiting out a real 10-minute timer end-to-end.
