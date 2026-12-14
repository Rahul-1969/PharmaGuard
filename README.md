# PharmaGuard

PharmaGuard is a hybrid Hyperledger Fabric and Spring Boot/PostgreSQL system for pharmaceutical package provenance tracking, consumer verification, anomaly reporting, and regulatory compliance.

## Architecture Overview

1. **Frontend (`frontend/`)**: React 19 + TypeScript 6 + Vite 8 SPA serving public consumer verification/reporting and role-gated supply-chain, manufacturer, authority, and admin dashboards.
2. **Backend API (`backend/`)**: Spring Boot 4.1.1 (Java 21) REST API managing authentication/2FA, organization onboarding, off-chain caching/reporting in PostgreSQL, and Hyperledger Fabric Gateway interactions.
3. **Database (PostgreSQL 16)**: Stores users, organizations (`uk_organization_org_name_normalized` uniqueness), OTPs, consumer scan histories, anomaly reports, and the `manufacturer_packages` dashboard index.
4. **Blockchain (`blockchain/`)**: Hyperledger Fabric v2.5.16 network running Java chaincode (`pharmaguard-contract`) on channel `pharmaguard-channel` as the authoritative source of truth for package identity, ownership custody, expiry, and lifecycle states.

## Folder Structure

- `backend/`: Spring Boot Java 21 API, authentication/2FA, PostgreSQL integration, database migrations, and Fabric Gateway client.
- `blockchain/`: Hyperledger Fabric v2.5 test-network configuration, bootstrap script (`install-fabric.sh`), and Java chaincode (`chaincode/pharmaguard-contract`).
- `frontend/`: React + TypeScript + Vite SPA.
- `docs/`: Architecture, API reference, blockchain design, database schema, security architecture, verification summary, and known limitations.
- `scripts/`: Directory placeholder (`scripts/.gitkeep` tracked; local diagram helper scripts remain untracked).

## Prerequisites

- **Java 21 JDK** (required for both `backend/` and `blockchain/chaincode/pharmaguard-contract`)
- **Docker Engine & Docker Compose v2** (PostgreSQL `16-alpine` and Hyperledger Fabric `2.5.16` / `fabric-ca:1.5.17`)
- **Node.js 20+ LTS & npm** (for Vite 8 / React 19 frontend)
- **WSL2 / Bash** (required on Windows for Fabric scripts: `install-fabric.sh`, `network.sh`, `upgrade.sh`)
- **`psql`** (or run `psql` inside the `pharmaguard-db` container)

## Environment Configuration

Copy `.env.example` to `.env` at the repository root before running locally or deploying (never commit real `.env` files):

```bash
cp .env.example .env
```

Generate a Base64-encoded >=256-bit `JWT_SECRET`:

```bash
openssl rand -base64 32
```

| Variable | Profile / Scope | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Backend | `local` for dev defaults (`application-local.yml`), `prod` for locked-down production (`application-prod.yml`). |
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | Backend | PostgreSQL JDBC URL and credentials. |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Docker Compose | PostgreSQL container initialization credentials. |
| `CORS_ALLOWED_ORIGINS` | Backend | Comma-separated allowed browser origins (e.g., `http://localhost:5173` locally). Empty in base/prod fails closed. |
| `TRUSTED_PROXY_IPS` | Backend | Comma-separated reverse-proxy IP literals allowed to supply `X-Forwarded-For` for report rate limiting (empty by default). |
| `JWT_SECRET`, `JWT_EXPIRATION_MS` | Backend | Base64 HMAC signing key (>=256 bits) and token TTL in milliseconds. |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_FROM_ADDRESS` | Backend | SMTP server settings for supply-chain 2FA and consumer login OTP emails. |
| `JPA_DDL_AUTO`, `ACTUATOR_HEALTH_SHOW_DETAILS` | Backend | Base/prod defaults (`validate`, `never`); overridden in `local` profile (`update`, `always`). |
| `FABRIC_PEER_ENDPOINT`, `FABRIC_PEER_HOST_OVERRIDE`, `FABRIC_PEER_TLS_CERT_PATH` | Backend | Fabric peer gRPC endpoint, TLS host override, and peer TLS CA cert path. |
| `FABRIC_CHANNEL_NAME`, `FABRIC_CHAINCODE_NAME` | Backend | Target Fabric channel (`pharmaguard-channel`) and chaincode (`pharmaguard`). |
| `FABRIC_IDENTITY_CERT_PATH`, `FABRIC_IDENTITY_KEY_PATH`, `FABRIC_MSP_ID` | Backend | Fabric Gateway X.509 signcert, private key/keystore path, and MSP ID (`Org1MSP`). |
| `REPORT_UPLOAD_DIR` | Backend | Local directory for uploaded consumer report images (`./uploads/reports`). |
| `VITE_API_BASE_URL` | Frontend | Optional backend origin prefix (leave empty when reverse-proxied or using Vite dev proxy). |
| `VITE_DEV_BACKEND_URL` | Frontend (dev) | Optional Vite dev proxy target override (defaults to `http://localhost:8080`). |

## Local Setup & Startup Guide

### 1. Install Hyperledger Fabric Binaries & Images *(WSL2 / Linux Bash)*
`blockchain/fabric-samples/bin/`, `builders/`, `config/`, and generated crypto under `organizations/` are git-ignored. Download the matching Fabric 2.5.16 binaries and Docker images once:

```bash
cd blockchain
./install-fabric.sh -f 2.5.16 -c 1.5.17 docker binary
```

### 2. Start Fabric Network, Create Channel & Deploy Chaincode *(WSL2 / Linux Bash)*
From `blockchain/fabric-samples/test-network`:

```bash
cd blockchain/fabric-samples/test-network
export PATH="$(pwd)/../bin:$PATH"

# Start peers, orderer, and Certificate Authorities; create and join pharmaguard-channel
./network.sh up createChannel -c pharmaguard-channel -ca

# Initial chaincode deployment (v1.0, sequence 1)
./network.sh deployCC -c pharmaguard-channel -ccn pharmaguard -ccp ../../chaincode/pharmaguard-contract -ccl java -ccv 1.0 -ccs 1
```

*(For subsequent upgrades on an existing channel, use `blockchain/fabric-samples/test-network/upgrade.sh` with `CC_VERSION` / `CC_SEQUENCE` environment overrides; see [docs/BLOCKCHAIN.md](docs/BLOCKCHAIN.md).)*

### 3. Start PostgreSQL *(Windows PowerShell or Linux/WSL)*
From the repository root (after configuring `POSTGRES_*` in `.env`):

```bash
docker compose up -d postgres
```

### 4. Start the Backend *(Windows vs Linux/WSL)*
Ensure `FABRIC_PEER_TLS_CERT_PATH`, `FABRIC_IDENTITY_CERT_PATH`, and `FABRIC_IDENTITY_KEY_PATH` point to the crypto artifacts generated in Step 2 (the `local` profile defaults relative to `backend/` to `../blockchain/fabric-samples/test-network/organizations/...`).

**Windows (PowerShell):**
Ensure JDK 21 is on `JAVA_HOME` (or installed at the fallback Adoptium JDK 21 path), then run from `backend/`:
```powershell
cd backend
.\run-backend.cmd spring-boot:run
```

**Linux / WSL (Bash):**
```bash
set -a && source .env && set +a
export SPRING_PROFILES_ACTIVE="${SPRING_PROFILES_ACTIVE:-local}"
cd backend
./mvnw spring-boot:run
```

- First boot under `SPRING_PROFILES_ACTIVE=local` (`JPA_DDL_AUTO=update`) initializes the relational tables. In production (`prod`), run against an already-migrated schema with `JPA_DDL_AUTO=validate`.
- Health endpoints: `GET /api/health` (lightweight API liveness) and `GET /actuator/health` (PostgreSQL connectivity probe; details hidden when `ACTUATOR_HEALTH_SHOW_DETAILS=never`).

### 5. Apply Database Migration `001` & Bootstrap Initial `ADMIN`
Flyway/Liquibase is not configured, so database migrations must be applied manually via `psql` once the `organization` table exists:

**Windows (PowerShell):**
```powershell
Get-Content -Raw "backend\src\main\resources\db\migration\001_organization_normalized_org_name_unique_index.sql" | docker exec -i pharmaguard-db psql -U postgres -d pharmaguard -v ON_ERROR_STOP=1
```

**Linux / WSL (Bash):**
```bash
docker exec -i pharmaguard-db psql -U postgres -d pharmaguard -v ON_ERROR_STOP=1 < backend/src/main/resources/db/migration/001_organization_normalized_org_name_unique_index.sql
```

Generate a BCrypt hash locally for the initial admin password (never reuse fixture hashes or commit real credentials):

```bash
# Option A (Apache htpasswd):
htpasswd -nbBC 10 "" "<YOUR_ADMIN_PASSWORD>" | tr -d ':\n'
# Option B (Python bcrypt):
python3 -c 'import bcrypt, getpass; pw=getpass.getpass().encode(); print(bcrypt.hashpw(pw, bcrypt.gensalt(10)).decode())'
```

Insert the first `ADMIN` account (supply-chain 2FA sends an OTP via SMTP, so `<ADMIN_EMAIL>` must point to an accessible inbox):

```bash
docker exec -i pharmaguard-db psql -U postgres -d pharmaguard -v ON_ERROR_STOP=1 -c "
INSERT INTO public.users (username, password, email, account_type, role, enabled, created_at)
VALUES ('admin', '<BCRYPT_HASH>', '<ADMIN_EMAIL>', 'SUPPLY_CHAIN', 'ADMIN', true, NOW());
"
```

### 6. Start the Frontend *(Windows PowerShell or Linux/WSL)*
```bash
cd frontend
npm install
npm run dev
```
The Vite dev server starts at `http://localhost:5173` and proxies `/api` and `/actuator` to `VITE_DEV_BACKEND_URL` (default `http://localhost:8080`). For production deployments behind a reverse proxy or separate backend domain, set `VITE_API_BASE_URL` and configure `CORS_ALLOWED_ORIGINS` on the backend.

## Running Automated Tests & Builds

- **Backend (Windows):** `cd backend && .\run-backend.cmd test`
- **Backend (Linux/WSL):** `cd backend && ./mvnw test`
- **Chaincode (Windows):** `cd blockchain\chaincode\pharmaguard-contract && .\gradlew.bat test --rerun-tasks`
- **Chaincode (Linux/WSL):** `cd blockchain/chaincode/pharmaguard-contract && ./gradlew test --rerun-tasks`
- **Frontend lint & build:** `cd frontend && npm run lint && npm run build`

## Key Prototype Limitations

- All backend-to-Fabric transactions submit under a single shared `Org1MSP` (`Admin@org1.example.com`) gateway identity; per-organization custody ownership and role permissions are enforced by the Spring Boot backend (`PackageAuthorizationService`) rather than on-chain per-organization MSP certificates.
- Fabric ledger writes and PostgreSQL `manufacturer_packages` updates are two-phase (non-XA); external peer CLI mutations do not trigger a block listener to refresh `last_known_state`.
- See [docs/KNOWN_BUGS_AND_LIMITATIONS.md](docs/KNOWN_BUGS_AND_LIMITATIONS.md) for the complete list of resolved fixes and remaining limitations.
