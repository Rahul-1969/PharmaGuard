# PharmaGuard - Security Architecture

This document describes the security model, authentication flows, authorization logic, and known security limitations of the PharmaGuard system (updated through Phase 1B.3.4).

## Authentication
PharmaGuard eschews traditional session cookies in favor of stateless JSON Web Tokens (JWT) for all roles.

### Password Hashing
- Manufacturer, Distributor, Wholesaler, Pharmacy, Admin, and Authority roles possess passwords.
- Passwords are conventionally hashed using `BCryptPasswordEncoder` prior to database storage.

### 2FA & OTP Flows
- **Supply Chain**: Users log in by submitting a username/password (`/api/auth/login`). If valid, the system generates an OTP, hashes it, stores it in `otp_codes` (with `purpose = SUPPLY_CHAIN_2FA`, rate-limited to 3 sends per 10 minutes), and sends it via SMTP (`EmailServiceImpl`). The user then submits the raw OTP to `/api/auth/verify-2fa` to receive their JWT.
- **Consumers**: Consumers are passwordless. They submit their email to `/api/public/auth/consumer/request-otp`. The system creates an OTP (with `purpose = CONSUMER_LOGIN`) and emails it. The consumer exchanges the OTP at `/api/public/auth/consumer/verify-otp` for a consumer JWT. 
- OTPs are protected against replay via a `consumed` boolean and against brute force via an `attempt_count` column.

### JWT Handling
- Issued tokens are signed using a secret key (defined in `application.yml`).
- Tokens encapsulate the user's `sub` (username/email) and `role` claims.
- The `JwtAuthenticationFilter` intercepts requests, validates the signature/expiration, and constructs a `UsernamePasswordAuthenticationToken` for the Spring Security context.

## Authorization (RBAC and Data Isolation)

### Role-Based Access Control (RBAC)
Endpoints are heavily restricted by role using Spring Security path matchers and method-level annotations.
- `ADMIN`: Global overview, organization approval, account provisioning, report escalation, and terminal compliance state updates (`RECALLED`, `EXPIRED`, `BLOCKED`).
- `AUTHORITY`: Restricted to viewing only `ESCALATED_TO_AUTHORITY` reports, appending review notes, and issuing regulatory `RECALLED` / `BLOCKED` transitions on non-terminal packages via `/api/authority/packages/{packageId}/recall` and `/block` (enabled `AUTHORITY` accounts; if an `Organization` is linked, requires `APPROVED`).
- `MANUFACTURER` / `DISTRIBUTOR` / `WHOLESALER` / `PHARMACY`: Restricted via `PackageAuthorizationService` to packages owned by their `APPROVED` organization on the Fabric ledger, with role-gated lifecycle transitions and `createPackage` restricted to `MANUFACTURER`.
- `CONSUMER`: Restricted to scanning packages and viewing their personal scan history.

### Organization Approval Gates
Supply chain accounts (e.g. `MANUFACTURER`) are functionally locked out of domain actions if their linked `Organization` is not in the `APPROVED` state. Endpoints such as `GET /api/manufacturer/packages` enforce this by checking the user's organization status and throwing `OrganizationNotApprovedException` (resulting in a 403 Forbidden).

### Manufacturer Data Isolation
A Manufacturer user can never query or list packages belonging to another organization. Database queries explicitly filter by `organization_id`. Furthermore, the Manufacturer can only view `consumer_reports` that correspond to `packageId`s owned by their organization.

### Anomaly Detection & Consumer Privacy
When a consumer scans a package (`GET /api/consumer/verify/{packageId}`), the system runs the `ScanAnomalyService` logic to identify flags (`EXPIRED_BUT_SOLD`, `PROVENANCE_MISMATCH`, etc.). The scan event is logged in `consumer_scan_history` tied to their email. Consumer details (email) are not exposed to the Manufacturer or Authority; they see only the abstract report and uploaded evidence.

## Known Security and Process Findings

1. **Spring Security Dispatch / 401 vs 403 Issue**: 
   A known limitation in the Spring Security architecture causes role-mismatches to frequently manifest as `401 Unauthorized` instead of `403 Forbidden`. This occurs because exceptions triggered deep in controller logic or via specific authorization checks forward the request to the `/error` endpoint. The `JwtAuthenticationFilter` may not re-authenticate the `/error` dispatch properly, losing the security context and defaulting to a 401. This is a framework configuration quirk and not an authentication bypass.

2. **Tooling & Evidence Hygiene (OTP Logging)**:
   In past development sessions (Phases 1-3), automated testing agents repeatedly included raw user-supplied OTPs in their bash command logs and outputs. This represented an evidence-hygiene issue where ephemeral secrets were persisted in development logs. The system itself does not leak OTPs; they are securely hashed in the database.

3. **Secret Management**:
   The current application configuration (`application.yml` and `.env`) relies on environment variables for database credentials, JWT secrets, and SMTP configurations. Care must be taken to ensure these environments remain secure in production deployment.

4. **Single Shared Fabric Identity (`Org1MSP`)**:
   `FabricGatewayConfig` connects and signs all transactions with a single shared `Admin@org1.example.com` (`Org1MSP`) identity. Per-organization custody and role authorization are enforced in `PackageAuthorizationService`, not independently via on-chain Fabric MSP identities.
