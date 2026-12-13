# Known Bugs, Limitations, and Architectural Boundaries

This document records the verified runtime behavior, accepted limitations, and remaining open defects in PharmaGuard following Phases 1-4, post-Phase-4 security/authorization hardening, configuration profile isolation, and the `pharmaguard` v1.1 (sequence 2) chaincode deployment.

## Resolved Hardening Milestones
- **Cross-Organization Transfer / State-Update Ownership Gap:** Resolved at the backend layer in `PackageAuthorizationService` (`ChaincodeTestController` endpoints), verified against PostgreSQL (`Organization` approval status) and authoritative Fabric ledger state.
- **State-Update TOCTOU Window:** Mitigated by the 4-argument `updatePackageState(packageId, expectedCurrentOwner, expectedCurrentState, newState)` chaincode signature; `PharmaGuardChaincodeService` enforces synchronous `transaction.submit()` commit confirmation and `ChaincodeExceptionHandler` maps precondition mismatches and Fabric MVCC/phantom-read commit conflicts to HTTP `409`.
- **Chaincode Repo-vs-Ledger Drift:** Resolved. `pharmaguard` v1.1 (sequence 2) is committed on `pharmaguard-channel` and matches the repository source.
- **AUTHORITY Compliance Workflow Implemented:** Dedicated `/api/authority/packages/{packageId}/recall` and `/api/authority/packages/{packageId}/block` endpoints let enabled `AUTHORITY` users (with optional linked `Organization` verified `APPROVED`) recall or block non-terminal packages without general state override.
- **Database Normalized Organization Uniqueness:** Migration `001_organization_normalized_org_name_unique_index.sql` creates `uk_organization_org_name_normalized` (`LOWER(BTRIM(org_name))`) on `public.organization`.
- **Report Contract & Dev Proxy Alignment:** `AdminReports.tsx` uses the `ReportStatus` enum (`SUBMITTED`, `UNDER_REVIEW`, `ESCALATED_TO_AUTHORITY`, `RESOLVED`, `REJECTED`) and fetches report photos via authenticated `Bearer` requests (`getAdminReportPhoto`); `PackageQuery.tsx` and `frontend/src/types/package.ts` align on `currentState` and `RecallStatus`; `frontend/vite.config.ts` proxies both `/api` and `/actuator` using `VITE_DEV_BACKEND_URL`.

---

## Accepted Architectural & Functional Gaps

1. **Backend-Enforced Ownership with Single Shared Fabric Identity (`Org1MSP`):**
   Ownership and role-to-transition rules are enforced in the Spring Boot backend (`PackageAuthorizationService`) against the ledger rather than via on-chain per-organization MSP identities. The Fabric Gateway (`FabricGatewayConfig`) still connects and submits all transactions using the single shared `Admin@org1.example.com` (`Org1MSP`) identity. Hyperledger Fabric peers cannot independently authenticate which supply-chain organization or Spring Security role originated a request.

2. **Legacy Fixture Packages Unmanageable by Non-Admin Users:**
   Historical ledger packages whose `currentOwner` is a non-canonical legacy string (e.g., `"Manufacturer A"`, `"Distributor X"`) cannot be uniquely mapped to an `APPROVED` PostgreSQL `Organization` record by `PackageAuthorizationService`. Ordinary supply-chain users (`MANUFACTURER`, `DISTRIBUTOR`, `WHOLESALER`, `PHARMACY`) are deterministically rejected with `403`. `ADMIN` retains terminal compliance state access (`RECALLED`, `EXPIRED`, `BLOCKED`), and `AUTHORITY` retains `RECALLED` / `BLOCKED` regulatory transitions.

3. **Downstream Manufacturer Recall Restriction:**
   `PackageAuthorizationService` requires the caller's approved organization to be the ledger `currentOwner`, so a `MANUFACTURER` cannot recall a package once custody moves downstream (`DISTRIBUTOR`, `WHOLESALER`, `PHARMACY`). Emergency recalls or blocks on downstream packages can be executed by `AUTHORITY` (`/api/authority/packages/{packageId}/recall`, `/block`) or `ADMIN` (`/api/chaincode/test-update/{packageId}`).

4. **PostgreSQL `manufacturer_packages` Index & `last_known_state` Staleness:**
   The `manufacturer_packages` table (introduced for manufacturer dashboard pagination) caches `last_known_state` on `createPackage` without a Fabric block event listener. Subsequent transfers and state updates on the ledger leave `last_known_state` stale until queried directly. Detail views (`/api/manufacturer/packages/{packageId}`) query live ledger state from Fabric.

5. **Historical Pre-Recreation Ledger Data:**
   Packages created before earlier local test-network recreation no longer exist on the ledger; only current `pharmaguard-channel` ledger packages are queryable.

6. **Blocked Legacy Seed Consumer Account Configuration:**
   Any account provisioned with `role = CONSUMER` but `account_type = SUPPLY_CHAIN` is blocked by design from consumer OTP login because `ConsumerAuthController.isEligibleConsumer()` requires `AccountType.CONSUMER`.

---

## Known Open Bugs & UX/Deployment Quirks

7. **Admin URL Security Response (`401` vs `403`):**
   URL-level security rules on `/api/admin/**` (and `/error` dispatches where security context is not re-populated) return `401 Unauthorized` instead of `403 Forbidden` for authenticated users lacking the `ADMIN` role, whereas `@PreAuthorize`-guarded controller methods return `403 Forbidden`.

8. **Report `reviewedBy` Always Stored as `null` (`resolveCurrentUserId()`):**
   Both `ReportController.resolveCurrentUserId()` and `AuthorityController.resolveCurrentUserId()` return `null` because `UserRepository` is not queried to resolve the numeric user ID from `Authentication.getName()`. Auditability relies on request/JWT username context rather than `consumer_reports.reviewed_by`.

9. **`PROVENANCE_CONFLICT` Anomaly Unreachable via Consumer Verify:**
   `ConsumerController.verifyPackage` passes `verifyingParty = ""` to `chaincodeService.verifyPackage(...)`, causing the chaincode to return `provenanceStatus = "NOT_CHECKED"`. Consequently, the `PROVENANCE_CONFLICT` branch in `ScanAnomalyService.evaluate(...)` is never triggered from `/api/consumer/verify/{packageId}`.

10. **Mid-Session JWT Expiry Not Intercepted:**
    `AuthContext` validates JWT expiration (`isTokenExpired`) when reading `sessionStorage` on app startup, but `fetchWithAuth` in `frontend/src/api/client.ts` does not intercept `401` responses mid-session to clear expired tokens and redirect to login.

11. **Chaincode Endpoints Still Named `/api/chaincode/test-*`:**
    Production supply-chain endpoints (`createPackage`, `transferPackage`, `updatePackageState`, `queryPackage`, `verifyPackage`) remain mounted under `/api/chaincode/test-create`, `/api/chaincode/test-transfer/{packageId}`, `/api/chaincode/test-update/{packageId}`, `/api/chaincode/test-query/{packageId}`, and `/api/chaincode/test-verify/{packageId}` (now authenticated and role/ownership-gated).

12. **Production Hosting & Reverse-Proxy Routing (`VITE_API_BASE_URL` Empty Default):**
    `frontend/src/api/client.ts` defaults `VITE_API_BASE_URL` to `''`. In local development, `frontend/vite.config.ts` proxies both `/api` and `/actuator` to `VITE_DEV_BACKEND_URL` (default `http://localhost:8080`). Production hosting requires either setting `VITE_API_BASE_URL` to the backend origin or placing a reverse proxy in front of the frontend and backend for both `/api` and `/actuator/health`.

13. **Remaining UI Styling Cleanup:**
    Legacy Phase 4 pages (`ManufacturerDashboard.tsx`, `ManufacturerPackageDetail.tsx`, `ManufacturerReports.tsx`, and portions of `AuthorityReports.tsx`) still use unconfigured Tailwind utility classes rather than the CSS-variable components in `frontend/src/index.css`. Additionally, the `Recall Package` and `Block Package` buttons in `AuthorityReports.tsx` appear on every report row regardless of package state.
