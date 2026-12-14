# PharmaGuard - Project Overview

## Purpose and Problem Statement
PharmaGuard is a blockchain-based pharmaceutical verification and provenance management system designed to improve the traceability, authenticity verification, and security of individual medicine packages throughout the pharmaceutical supply chain. The project addresses issues such as counterfeit medicines, cloned package identities, unauthorized transfers, expired medicines, recalled medicines, and gaps in supply-chain traceability. Unlike conventional systems that focus on bulk tracking, PharmaGuard assigns each medicine package a unique digital identity and tracks its entire lifecycle on a blockchain ledger.

## Objectives and Major Features
- **Individual Package Traceability**: Track medicines at the package level instead of the batch level.
- **Provenance Verification**: Enable consumers and supply-chain participants to verify package authenticity and lifecycle history.
- **Anomaly Detection (Phases 1-4)**: Detect anomalies such as suspected counterfeits, tampered packaging, provenance mismatches, expired sales, and recalled medicine availability.
- **Role-Based Access Control**: Strict segregation of capabilities between Manufacturers, Distributors, Wholesalers, Pharmacies, Consumers, Authorities, and Admins.
- **Organization Approval Workflow**: Ensure that only approved organizations can participate in the supply chain and manage packages.
- **Consumer Reporting**: Empower consumers to submit reports with evidence for suspicious packages, driving anomaly engine responses and authority escalation.

## Tech Stack
- **Backend**: Java 21, Spring Boot, Spring Security (JWT-based Auth), Spring Data JPA, Maven.
- **Database**: PostgreSQL (Relational schema for off-chain caching, indexing, users, organizations, and reports).
- **Blockchain**: Hyperledger Fabric (Test Network, Java Chaincode) with Fabric Gateway.
- **Frontend**: React (TypeScript), Vite, Tailwind CSS (or similar styling framework), React Router.

## Users and Roles
- **MANUFACTURER**: Creates packages, marks `MANUFACTURED`/`DISPATCHED`, transfers custody, views owned packages/reports via dashboard, and recalls owned stock prior to downstream dispatch.
- **DISTRIBUTOR / WHOLESALER / PHARMACY**: Supply chain entities that mark `RECEIVED`/`DISPATCHED` (or `AVAILABLE`/`SOLD`/`RETURNED` at Pharmacy) and transfer packages within `PackageAuthorizationService` rules.
- **CONSUMER**: Authenticates via OTP, scans/verifies packages, submits anomaly reports, views personal scan history.
- **AUTHORITY**: Regulatory oversight role that reviews escalated anomaly reports, records review notes, and issues downstream `RECALLED` or `BLOCKED` compliance actions.
- **ADMIN**: Manages user accounts, organization approvals, initial oversight, and compliance terminal actions (`RECALLED`, `EXPIRED`, `BLOCKED`).

## High-Level Architecture
The system consists of three main tiers:
1. **Frontend Client**: Provides role-specific portals (Consumer scanning, Manufacturer dashboard, Admin panel).
2. **Spring Boot Backend**: Serves as the API gateway, handles relational data (users, organizations, reports), orchestrates authentication (OTP + JWT), and acts as the Fabric client.
3. **Hyperledger Fabric**: Serves as the immutable source-of-truth for package state, ownership, and provenance history. The backend maintains an off-chain index (`manufacturer_packages` table) for efficient querying while fetching live `currentState` from the blockchain during detailed views.

## Package Lifecycle
A package flows through states representing its physical lifecycle:
`REGISTERED` -> `MANUFACTURED` -> `DISPATCHED` -> `RECEIVED` -> `AVAILABLE` -> `SOLD` (`-> RETURNED -> AVAILABLE`), or terminal `RECALLED` / `EXPIRED` / `BLOCKED`.
End-to-end supply chain ownership authorization and lifecycle transitions are enforced by `PackageAuthorizationService` and `PharmaGuardContract` (v1.1, sequence 2).

## Phase 1–4 Summary
- **Phase 1 (Consumer OTP + Scan History)**: Implemented consumer authentication via email OTP and maintained personal scan histories.
- **Phase 2 (Supply-chain 2FA + Organization Approval)**: Added 2FA authentication for supply chain users and an admin-driven organization approval workflow (`PENDING_APPROVAL`, `APPROVED`, etc.).
- **Phase 3 (Anomaly Detection)**: Developed the anomaly detection engine to flag packages during scans based on lifecycle state, provenance mismatch, or expiration.
- **Phase 4 (Manufacturer Dashboard + Complaint Visibility + Authority Escalation)**: Implemented manufacturer dashboards, decoupled live Fabric state from stale DB index, isolated complaint visibility by owning organization, and enabled Authority escalation/review notes. **Phases 1-4 are frozen.**

## Known Limitations
- The system currently enforces a "No background sync" architecture. The index (`lastKnownState`) in PostgreSQL remains stale until queried actively or synced through specific actions.
- Role-mismatch requests are handled explicitly with HTTP `403 Forbidden` JSON responses via `SecurityConfig` (`AccessDeniedHandler`, with `/error` permitted) and `ChaincodeExceptionHandler` (`AccessDeniedException`, `OrganizationNotApprovedException`), while unauthenticated or invalid/expired JWT requests return HTTP `401 Unauthorized` via `JwtAuthenticationEntryPoint`.
- The system does not prove chemical authenticity, only digital identity and provenance verification.
