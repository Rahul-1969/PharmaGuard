# PharmaGuard - Folder Structure

This document outlines the high-level repository structure for the PharmaGuard project.

## Root Directory (`<repo-root>/`)

- `backend/`: Contains the Spring Boot Java API application.
- `frontend/`: Contains the React (TypeScript) Single Page Application.
- `blockchain/`: Contains the Hyperledger Fabric chaincode and network deployment scripts.
- `docs/`: Contains all authoritative Markdown documentation (you are here), including `KNOWN_BUGS_AND_LIMITATIONS.md` and `TESTING_AND_VERIFICATION.md`.
- `scripts/`: Contains utility scripts (e.g., Python or Bash) used during development or setup.
- `uploads/`: Local storage directory for user-uploaded media (e.g. `uploads/reports` for consumer complaint photos).
- `README.md`: The main entry-point documentation for the repository.

## Backend Structure (`backend/`)

- `src/main/java/com/pharmaguard/backend/`:
  - `controller/`: REST API endpoint definitions (e.g. `AuthController.java`, `ConsumerController.java`).
  - `service/`: Business logic implementations (e.g. `ScanAnomalyService.java`, `ConsumerReportService.java`).
  - `model/`: JPA Entities mapping to the PostgreSQL database (e.g. `User.java`, `ManufacturerPackage.java`).
  - `repository/`: Spring Data JPA interfaces.
  - `security/`: JWT authentication filters and Spring Security configurations (`SecurityConfig.java`).
  - `dto/`: Data Transfer Objects for API requests and responses.
  - `exception/`: Custom exception classes and global handlers.
- `src/main/resources/`: Configuration files (e.g. `application.yml`).
- `target/`: (Generated) Maven build output directory containing compiled `.class` files and the final `.jar`.

## Frontend Structure (`frontend/`)

- `src/`:
  - `api/`: API clients (e.g., `axios` interceptors in `client.ts`).
  - `components/`: Reusable React components (UI elements, `ProtectedRoute.tsx`, `QRScanner.tsx`).
  - `context/`: React context providers (e.g. `AuthContext.tsx` for global state).
  - `hooks/`: Custom React hooks (`useAuth.ts`).
  - `pages/`: Full-page views organized by domain (`admin/`, `manufacturer/`, `ConsumerLogin.tsx`).
  - `types/`: TypeScript interface definitions.
- `public/`: Static assets (images, SVGs).
- `dist/`: (Generated) Vite build output containing the minimized, production-ready static site.
- `node_modules/`: (Generated) Installed npm dependencies.

## Blockchain Structure (`blockchain/`)

- `chaincode/pharmaguard-contract/`:
  - `src/main/java/.../contract/`: Java smart contract source code (`PharmaGuardContract.java`, `model/Package.java`).
  - `build.gradle`: Build configuration for the chaincode.
- `fabric-samples/test-network/`:
  - Fork of the official Hyperledger Fabric test network (v2.5.x LTS).
  - Contains scripts (`network.sh`) and Docker Compose files (`compose/`) to spin up the local development network with orgs, peers, and CAs.
