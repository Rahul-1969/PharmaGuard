// TypeScript types matching the backend Consumer Reporting DTOs (spec section 14)

export type ReportReason =
    | 'SUSPECTED_COUNTERFEIT'
    | 'PACKAGING_TAMPERED'
    | 'PROVENANCE_MISMATCH'
    | 'EXPIRED_BUT_SOLD'
    | 'RECALLED_BUT_AVAILABLE'
    | 'OTHER';

export type ReportStatus =
    | 'SUBMITTED'
    | 'UNDER_REVIEW'
    | 'ESCALATED_TO_AUTHORITY'
    | 'RESOLVED'
    | 'REJECTED';

/** Matches the backend CreateReportRequest DTO fields (photo is a separate FormData entry). */
export interface CreateReportRequest {
    packageId: string;
    reason: ReportReason;
    description?: string;
    reporterContact?: string;
}

/** Matches the backend ReportResponse DTO. photoPath is never exposed; hasPhoto is the flag. */
export interface ReportResponse {
    id: number;
    packageId: string;
    reason: ReportReason;
    description: string | null;
    reporterContact: string | null;
    status: ReportStatus;
    createdAt: string;    // ISO-8601 LocalDateTime
    updatedAt: string;    // ISO-8601 LocalDateTime
    hasPhoto: boolean;
    reviewNotes: string | null;
    reviewedBy: number | null;
}

export const REPORT_REASON_LABELS: Record<ReportReason, string> = {
    SUSPECTED_COUNTERFEIT:    'Suspected Counterfeit',
    PACKAGING_TAMPERED:       'Packaging Tampered / Damaged',
    PROVENANCE_MISMATCH:      'Provenance / Origin Mismatch',
    EXPIRED_BUT_SOLD:         'Expired Product Being Sold',
    RECALLED_BUT_AVAILABLE:   'Recalled Product Still Available',
    OTHER:                    'Other',
};
