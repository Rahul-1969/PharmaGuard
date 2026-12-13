export interface ChaincodeResponse {
    payload: string;
    transactionId?: string;
    commitStatus?: string;
}

export interface CreatePackageRequest {
    packageId: string;
    productId: string;
    batchId: string;
    manufacturer: string;
    manufacturingDate: string;
    expiryDate: string;
}

export interface TransferPackageRequest {
    packageId: string;
    currentOwner: string;
    newOwner: string;
}

export interface PackageData {
    packageId: string;
    productId: string;
    batchId: string;
    manufacturer: string;
    manufacturingDate: string;
    expiryDate: string;
    currentState: string;
    state?: string;
    currentOwner: string;
    recallStatus?: boolean;
    history?: any[];
}

export type RecallStatus = 'NOT_RECALLED' | 'RECALLED' | 'BLOCKED';

// Result format returned by the verify endpoint
export interface VerificationResult {
    packageId: string;
    recordedOwner?: string;
    verifyingParty?: string;
    provenanceStatus: string; // 'VERIFIED', 'PROVENANCE_CONFLICT', or 'NOT_CHECKED'
    expiryStatus: string;     // 'VALID' or 'EXPIRED'
    recallStatus: RecallStatus | string;
    anomalyFlag?: string;
    anomalyReason?: string | null;
    message?: string;
    details?: string;
}
