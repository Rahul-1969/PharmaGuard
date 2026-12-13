# PharmaGuard

PharmaGuard is a hybrid Hyperledger Fabric and Spring Boot/PostgreSQL system for pharmaceutical package provenance tracking, consumer verification, anomaly reporting, and regulatory compliance.

## Folder Structure

- `backend/`: Spring Boot Java 21 REST API, authentication/2FA, PostgreSQL integration, and Fabric Gateway client.
- `blockchain/`: Hyperledger Fabric v2.5 test-network configuration and Java chaincode (`pharmaguard-contract`).
- `frontend/`: React + TypeScript + Vite SPA for consumer, supply-chain, manufacturer, admin, and authority workflows.
- `docs/`: API, architecture, blockchain, security, database schema, and handoff documentation.
- `scripts/`: Reproducible diagram generation utilities for `docs/diagrams/`.

## Environment Configuration

Copy `.env.example` to `.env` before running locally or deploying (never commit real `.env` files).

| Variable | Profile / Scope | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Backend | `local` for dev defaults (`application-local.yml`), `prod` for locked-down production (`application-prod.yml`). |
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | Backend | PostgreSQL JDBC connection and credentials. |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Docker Compose | PostgreSQL container bootstrap values. |
| `CORS_ALLOWED_ORIGINS` | Backend | Comma-separated allowed browser origins (e.g. `http://localhost:5173` in local dev). |
| `JWT_SECRET`, `JWT_EXPIRATION_MS` | Backend | Base64-encoded >=256-bit HMAC signing key and token lifetime in ms. |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_FROM_ADDRESS` | Backend | SMTP relay configuration for 2FA and consumer OTP emails. |
| `JPA_DDL_AUTO`, `ACTUATOR_HEALTH_SHOW_DETAILS` | Backend | Production defaults (`validate`, `never`); overridden in `local` profile. |
| `FABRIC_PEER_ENDPOINT`, `FABRIC_PEER_HOST_OVERRIDE`, `FABRIC_PEER_TLS_CERT_PATH` | Backend | Fabric peer gRPC endpoint, TLS host override, and TLS CA certificate path. |
| `FABRIC_CHANNEL_NAME`, `FABRIC_CHAINCODE_NAME` | Backend | Target channel (`pharmaguard-channel`) and chaincode (`pharmaguard`). |
| `FABRIC_IDENTITY_CERT_PATH`, `FABRIC_IDENTITY_KEY_PATH`, `FABRIC_MSP_ID` | Backend | Fabric client X.509 certificate, private key path, and MSP ID (`Org1MSP`). |
| `REPORT_UPLOAD_DIR` | Backend | Directory for consumer report evidence images (`./uploads/reports`). |
| `VITE_API_BASE_URL` | Frontend | Optional backend origin prefix (leave empty when reverse-proxied or using Vite dev proxy). |
| `VITE_DEV_BACKEND_URL` | Frontend (dev) | Optional Vite dev server proxy target override (defaults to `http://localhost:8080`). |
