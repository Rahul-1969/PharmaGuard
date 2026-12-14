# PharmaGuard - API Reference

This document provides an inventory of the active REST API endpoints exposed by the Spring Boot backend.

## Authentication & Registration
| Method | Path | Auth Required | Role | Purpose |
|---|---|---|---|---|
| `POST` | `/api/auth/login` | None | Public | Trigger Email 2FA (OTP) for supply chain roles. Requires username and password. |
| `POST` | `/api/auth/verify-2fa` | None | Public | Verify 2FA OTP and return JWT for supply chain roles. |
| `POST` | `/api/public/auth/consumer/request-otp` | None | Public | Trigger Consumer login OTP via email. |
| `POST` | `/api/public/auth/consumer/verify-otp` | None | Public | Verify Consumer OTP and return JWT. |
| `POST` | `/api/public/auth/register-organization` | None | Public | Register a new organization and owner account. Status defaults to `PENDING_APPROVAL`. |

## Public / Anonymous endpoints
| Method | Path | Auth Required | Role | Purpose |
|---|---|---|---|---|
| `GET` | `/api/health` | None | Public | Lightweight backend liveness endpoint. |
| `GET` | `/actuator/health` | None | Public | Spring Boot Actuator health probe (checks PostgreSQL; hides details when `show-details=never`). |
| `GET` | `/api/public/verify/{packageId}` | None | Public | Anonymous package verification. Returns package details without anomaly flags or history logging. |
| `POST` | `/api/public/reports` | None | Public | Submit a consumer report/complaint (e.g. counterfeits). Supports `multipart/form-data` for photo uploads; rate-limited by client IP (`X-Forwarded-For` honored only from `TRUSTED_PROXY_IPS`). |

## Consumer Endpoints
| Method | Path | Auth Required | Role | Purpose |
|---|---|---|---|---|
| `GET` | `/api/consumer/verify/{packageId}` | Yes | `CONSUMER` | Authenticated verification. Returns package info along with `anomalyFlag` and `anomalyReason`. Logs scan history. |
| `GET` | `/api/consumer/scan-history` | Yes | `CONSUMER` | Retrieve the authenticated consumer's historical package scans. |

## Manufacturer Dashboard
*Note: All Manufacturer endpoints require the user's organization to be in the `APPROVED` state.*
| Method | Path | Auth Required | Role | Purpose |
|---|---|---|---|---|
| `GET` | `/api/manufacturer/packages` | Yes | `MANUFACTURER` | List all packages owned by the manufacturer's organization. |
| `GET` | `/api/manufacturer/packages/{packageId}` | Yes | `MANUFACTURER` | Get package details. Fetches `lastKnownState` from DB and live `currentState` from Fabric. |
| `GET` | `/api/manufacturer/reports` | Yes | `MANUFACTURER` | View consumer reports filed against packages owned by this manufacturer (reporter contact omitted). |
| `GET` | `/api/manufacturer/organization` | Yes | `MANUFACTURER` | Return the caller's approved organization `orgName`. |

## Administrator Endpoints
| Method | Path | Auth Required | Role | Purpose |
|---|---|---|---|---|
| `GET` | `/api/admin/users` | Yes | `ADMIN` | List all users in the system. |
| `PATCH`| `/api/admin/users/{id}/status` | Yes | `ADMIN` | Enable or disable a user account (self-disable and disabling the last active admin blocked). |
| `POST` | `/api/admin/authority` | Yes | `ADMIN` | Provision a validated `AUTHORITY` account (unique username/email, org-name collision check). |
| `GET` | `/api/admin/organizations` | Yes | `ADMIN` | List all registered organizations. |
| `GET` | `/api/admin/organizations/{id}` | Yes | `ADMIN` | Get organization details. |
| `POST` | `/api/admin/organizations/{id}/approve` | Yes | `ADMIN` | Approve a pending or suspended organization. |
| `POST` | `/api/admin/organizations/{id}/reject` | Yes | `ADMIN` | Reject a pending or suspended organization (`reviewNotes` <= 255 chars). |
| `POST` | `/api/admin/organizations/{id}/suspend` | Yes | `ADMIN` | Suspend an approved organization (`reviewNotes` <= 255 chars). |
| `GET` | `/api/admin/reports` | Yes | `ADMIN` | List all consumer reports. |
| `GET` | `/api/admin/reports/{id}` | Yes | `ADMIN` | Get report details. |
| `GET` | `/api/admin/reports/{id}/photo` | Yes | `ADMIN` | Fetch the uploaded photo for a report. |
| `PATCH`| `/api/admin/reports/{id}/status` | Yes | `ADMIN` | Advance report status along the allowed lifecycle (`SUBMITTED -> UNDER_REVIEW / ESCALATED_TO_AUTHORITY -> RESOLVED / REJECTED`) and record `reviewedBy`. |

## Authority Endpoints
| Method | Path | Auth Required | Role | Purpose |
|---|---|---|---|---|
| `GET` | `/api/authority/reports` | Yes | `AUTHORITY` | View all reports that have been `ESCALATED_TO_AUTHORITY`. |
| `PATCH`| `/api/authority/reports/{id}/notes` | Yes | `AUTHORITY` | Add review notes (<= 2000 chars) to an escalated report and record `reviewedBy`. |
| `POST` | `/api/authority/packages/{packageId}/recall` | Yes | `AUTHORITY` | Recall a non-terminal package via 4-arg chaincode preconditions. |
| `POST` | `/api/authority/packages/{packageId}/block` | Yes | `AUTHORITY` | Block a non-terminal package via 4-arg chaincode preconditions. |

## Chaincode Endpoints (Supply Chain & Compliance)
| Method | Path | Auth Required | Role | Purpose |
|---|---|---|---|---|
| `POST` | `/api/chaincode/test-create` | Yes | `MANUFACTURER` (Approved Org) | Create package on Fabric owned by caller's organization and index in DB. |
| `POST` | `/api/chaincode/test-transfer/{packageId}`| Yes | `MANUFACTURER`, `DISTRIBUTOR`, `WHOLESALER`, `PHARMACY` (Approved Owner) | Transfer ownership along supply chain (`PHARMACY` supported for `RETURNED` stock upstream). |
| `POST` | `/api/chaincode/test-update/{packageId}` | Yes | Supply Chain Roles / `ADMIN` (`ADMIN` limited to `RECALLED`, `EXPIRED`, `BLOCKED`) | Update lifecycle state (`updatePackageState`) with expected owner/state preconditions (`409` on stale/conflict). |
| `GET` | `/api/chaincode/test-query/{packageId}` | Yes | Supply Chain Roles, `ADMIN`, `AUTHORITY` | Query live package state on Fabric. |
| `GET` | `/api/chaincode/test-verify/{packageId}` | Yes | Supply Chain Roles, `ADMIN`, `AUTHORITY` | Evaluate `verifyPackage` on Fabric (supply-chain roles use server-derived org `orgName`; spoofing rejected with `403`). |
