# PharmaGuard - Blockchain Architecture

This document describes the Hyperledger Fabric blockchain integration that serves as the source-of-truth for pharmaceutical packages in the PharmaGuard system.

## Fabric Network Configuration
The project utilizes the `fabric-samples/test-network` infrastructure (Fabric v2.5.x LTS) for its development and testing environment.
- **Organizations**: Org1 and Org2 (standard test network configuration).
- **Consensus**: Single-node orderer (`orderer.example.com`).
- **Peers**: `peer0.org1.example.com` and `peer0.org2.example.com`.
- **CAs**: Certificate Authorities for Org1, Org2, and the Orderer are deployed to issue identities.
- **Channel**: `pharmaguard-channel` (chaincode `pharmaguard`, committed v1.1 sequence 2).

## Chaincode (Smart Contract)
The smart contract is developed in Java (`pharmaguard-contract`) using the `fabric-chaincode-shim` SDK and managed via Gradle.

### Asset (`Package`)
The primary asset modeled on the ledger is a `Package`.
- **Identity**: `packageId` (String).
- **Physical Attributes**: `productId`, `batchId`, `manufacturingDate`, `expiryDate`.
- **Current State**: `currentState` (`REGISTERED`, `MANUFACTURED`, `DISPATCHED`, `RECEIVED`, `AVAILABLE`, `SOLD`, `RETURNED`, `RECALLED`, `EXPIRED`, `BLOCKED`).
- **Ownership**: `currentOwner` (String) mapping to a supply-chain organization.

### Transactions
The `PharmaGuardContract` class exposes the following transactions:
- `@Transaction(intent = Transaction.TYPE.SUBMIT) createPackage(...)`: Instantiates a new package asset. Fails if the `packageId` already exists.
- `@Transaction(intent = Transaction.TYPE.SUBMIT) transferPackage(...)`: Transfers ownership. Verifies that the `expectedCurrentOwner` matches the ledger state before permitting the transfer to the `newOwner`.
- `@Transaction(intent = Transaction.TYPE.SUBMIT) updatePackageState(packageId, expectedCurrentOwner, expectedCurrentState, newState)`: Atomically verifies expected owner and expected state on-ledger before applying valid lifecycle transitions.
- `@Transaction(intent = Transaction.TYPE.EVALUATE) queryPackage(...)`: Retrieves the full state of a specific package by ID.
- `@Transaction(intent = Transaction.TYPE.EVALUATE) verifyPackage(...)`: Similar to `queryPackage`, but accepts a `verifyingParty` argument (intended for provenance/audit trailing, though history API usage is not currently fully realized in Phase 4).

## Gateway Integration
The Spring Boot backend interacts with Fabric using the Fabric Gateway SDK (`fabric-gateway`).
- The `PharmaGuardChaincodeService` in the backend holds the logic for creating gRPC connections to the Gateway peer.
- All gateway connections currently use the single shared `Admin@org1.example.com` (`Org1MSP`) identity (`FabricGatewayConfig`); caller-organization authorization is enforced in Spring Boot (`PackageAuthorizationService`) prior to submission.
- Reads use `contract.evaluateTransaction(...)`; writes use `proposal.endorse()` followed by synchronous `transaction.submit()`, failing on any non-`VALID` commit status (e.g., `MVCC_READ_CONFLICT` -> HTTP `409`).

## Blockchain vs. PostgreSQL Responsibilities
- **Blockchain (Fabric)**: Enforces business logic ensuring a package cannot be double-created, cannot be transferred by an unauthorized party (enforced via `expectedCurrentOwner` matching), and maintains the immutable truth of a package's state and expiry date. 
- **PostgreSQL**: Stores no authoritative package data. It only holds a `manufacturer_packages` index to permit SQL-based querying and joining (e.g., finding all packages for a specific manufacturer to display on a dashboard) without executing costly block iterations or CouchDB rich queries on the Fabric network. 
