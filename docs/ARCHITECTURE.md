# PharmaGuard - System Architecture

## Complete System Architecture
PharmaGuard operates as a hybrid decentralized application (dApp). It leverages a traditional client-server web architecture for user management, indexing, and rich media, while relying on a Hyperledger Fabric blockchain network for the immutable recording of pharmaceutical package states and ownership provenance.

The system is composed of four primary layers:
1. **Frontend Presentation Layer**: A React/TypeScript SPA handling role-based dashboards.
2. **Backend API Layer**: A Spring Boot REST API orchestrating authentication, database transactions, and blockchain gateway interactions.
3. **Relational Data Layer**: A PostgreSQL database persisting users, organizations, reports, and a cached index of packages.
4. **Blockchain State Layer**: A Hyperledger Fabric network executing Java chaincode to maintain the source-of-truth ledger for medicine packages.

## Backend / Frontend / Database / Fabric Architecture

### Frontend (React/TypeScript)
- Uses `React Router` for navigation and role-protected routes (`/manufacturer`, `/admin`, `/consumer`, `/authority`).
- Communicates with the backend exclusively via REST JSON APIs (`axios` or `fetch` clients).
- Maintains session identity via JWT stored in browser `sessionStorage` (`authUser`), with pre-flight expiration checks and mid-session `401` session clearing.

### Backend (Spring Boot 4.1.1 + Java 21)
- **Controllers**: Expose REST endpoints divided by domains (e.g., `ManufacturerDashboardController`, `ConsumerController`, `AdminController`).
- **Security**: Utilizes Spring Security filters (`JwtAuthenticationFilter`) to enforce JWT validation, parse claims (username, role), and construct a `SecurityContext`.
- **Services**: Business logic encapsulating anomaly detection (`ScanAnomalyService`), OTP generation (`OtpService`), and report escalation (`ConsumerReportService`).
- **Gateway**: `PharmaGuardChaincodeService` integrates with the Hyperledger Fabric Gateway SDK to invoke and evaluate chaincode transactions.

### Database (PostgreSQL)
- Acts as the primary store for off-chain concerns:
  - Identity management (`users`, `otp_codes`).
  - Access control and organization boundaries (`organization`).
  - User-generated content (`consumer_reports`, `consumer_scan_history`).
  - Caching/Indexing (`manufacturer_packages`), which allows fast list queries without flooding the blockchain network.

### Hyperledger Fabric
- Executes Java chaincode (`PharmaGuardContract.java`) handling strict asset-level transitions.
- Evaluates expected-owner (`transferPackage`) and expected-owner/expected-state TOCTOU preconditions (`updatePackageState`) under the shared `Org1MSP` gateway identity, while `PackageAuthorizationService` enforces caller organization ownership in Spring Boot.

## Backend ↔ Fabric Flow
The Spring Boot application acts as a Fabric Client.
1. When a user queries a package detail (`GET /api/manufacturer/packages/{id}`), the backend first retrieves the cached representation from PostgreSQL (`lastKnownState`).
2. It then submits an `EVALUATE` transaction (`queryPackage`) to the Fabric Gateway.
3. The response from Fabric (`currentState`) is merged with the PostgreSQL data before returning to the frontend.
4. When executing state changes (e.g., `createPackage`), the backend executes a `SUBMIT` transaction to Fabric, and upon successful block commit, inserts or updates the index record in PostgreSQL.

## PostgreSQL vs. Fabric Responsibilities
- **Fabric (Source-of-Truth)**: Package existence, current package lifecycle state, package physical attributes (batch ID, expiry date), and current organizational owner.
- **PostgreSQL (Index & Off-Chain)**: Organizations (approval status, names), Users (credentials, roles), OTP tracking, Consumer scan histories, Consumer anomaly reports (including uploaded photos), and the `manufacturer_packages` index used purely for list-rendering performance.

## Auth & Authz Architecture
- **Auth**: Consumers authenticate via Email-based OTP. Supply Chain roles (Manufacturer, Distributor, etc.) authenticate via password + Email 2FA (OTP). Successful authentication issues a JWT.
- **Authz**: Role-Based Access Control (RBAC) via `@PreAuthorize` or `SecurityConfig` path matchers. Business-logic authorization ensures a Manufacturer can only see packages owned by their specific `Organization`, and that their organization is in an `APPROVED` state.

## Package Lifecycle Flow
The package physical lifecycle dictates its blockchain state:
1. `REGISTERED`: Created by the owning approved Manufacturer.
2. `MANUFACTURED`: Physical production complete.
3. `DISPATCHED`: Dispatched between approved custody organizations (`MANUFACTURER` -> `DISTRIBUTOR` -> `WHOLESALER` -> `PHARMACY`).
4. `RECEIVED`: Received by Distributor, Wholesaler, or Pharmacy.
5. `AVAILABLE`: Released for sale by Pharmacy (or re-released from `RETURNED` by owning Manufacturer).
6. `SOLD` -> `RETURNED`: Post-sale and upstream return path.
7. `RECALLED` / `EXPIRED` / `BLOCKED`: Terminal compliance states.

## Verification and Reporting Flow
1. **Public vs. Consumer Verification**:
   - **Public Verification (`GET /api/public/verify/{packageId}`):** Executes read-only Fabric evaluation (`verifyPackage`) and returns provenance, deterministic ledger-timestamp expiry, and recall status directly from chaincode without running `ScanAnomalyService` or writing scan history.
   - **Authenticated Consumer Verification (`GET /api/consumer/verify/{packageId}`):** Requires an enabled `CONSUMER` JWT; evaluates `verifyPackage` and `queryPackage` on Fabric, runs `ScanAnomalyService` (`RECALL_OR_EXPIRY`, `SOLD_RESCAN`, `REPEAT_SCAN`, and `PROVENANCE_CONFLICT` when applicable), and persists the event to PostgreSQL (`consumer_scan_history`).
2. **Reporting**: Consumers submit complaints (`POST /api/public/reports`), attaching photos. The backend saves this in PostgreSQL under `consumer_reports`, identifying suspect packages without exposing reporter contact details to manufacturers.
3. **Escalation**: Admins review `SUBMITTED` or `UNDER_REVIEW` reports and can escalate them to `ESCALATED_TO_AUTHORITY` (or resolve/reject them).
4. **Authority Review & Compliance**: An enabled `AUTHORITY` user views `ESCALATED_TO_AUTHORITY` reports, appends `reviewNotes`, and can trigger regulatory `RECALLED` or `BLOCKED` transitions via `/api/authority/packages/{packageId}/recall` and `/block`.
