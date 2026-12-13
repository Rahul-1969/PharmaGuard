export interface ConsumerScanHistory {
    id: number;
    consumerEmail: string;
    packageId: string;
    scannedAt: string; // ISO datetime string
    provenanceStatus: string;
    expiryStatus: string;
    recallStatus: string;
    lifecycleState: string;
    anomalyFlag: string;
    anomalyReason: string | null;
}
