import React, { useEffect, useState } from 'react';
import { getAdminReportPhoto, getAdminReports, updateAdminReportStatus } from '../../api/client';
import type { ReportResponse, ReportStatus } from '../../types/report';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { StatusBadge } from '../../components/ui/StatusBadge';

const MAX_REVIEW_NOTES_LENGTH = 2000;

const BACKEND_REPORT_STATUSES: ReportStatus[] = [
    'SUBMITTED',
    'UNDER_REVIEW',
    'ESCALATED_TO_AUTHORITY',
    'RESOLVED',
    'REJECTED',
];

const getStatusBadgeType = (status: ReportStatus): 'success' | 'warning' | 'danger' | 'neutral' => {
    switch (status) {
        case 'RESOLVED':
            return 'success';
        case 'UNDER_REVIEW':
            return 'warning';
        case 'ESCALATED_TO_AUTHORITY':
            return 'danger';
        default:
            return 'neutral';
    }
};

export const AdminReports: React.FC = () => {
    const [reports, setReports] = useState<ReportResponse[]>([]);
    const [statusSelections, setStatusSelections] = useState<Record<number, ReportStatus>>({});
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [actionMessage, setActionMessage] = useState<string | null>(null);
    const [editingUpdate, setEditingUpdate] = useState<{ report: ReportResponse; targetStatus: ReportStatus } | null>(null);
    const [reviewNotesDraft, setReviewNotesDraft] = useState('');
    const [submittingId, setSubmittingId] = useState<number | null>(null);
    const [photoPreview, setPhotoPreview] = useState<{ reportId: number; url: string } | null>(null);
    const [photoLoadingId, setPhotoLoadingId] = useState<number | null>(null);

    const syncReportState = (data: ReportResponse[]) => {
        setReports(data);
        const initialSelections: Record<number, ReportStatus> = {};
        for (const report of data) {
            initialSelections[report.id] = report.status;
        }
        setStatusSelections(initialSelections);
        setError(null);
    };

    const fetchReports = async () => {
        try {
            setLoading(true);
            const data = await getAdminReports();
            syncReportState(data);
        } catch (err: any) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        let active = true;
        getAdminReports()
            .then((data) => {
                if (active) {
                    syncReportState(data);
                }
            })
            .catch((err: any) => {
                if (active) {
                    setError(err.message);
                }
            })
            .finally(() => {
                if (active) {
                    setLoading(false);
                }
            });
        return () => {
            active = false;
        };
    }, []);

    useEffect(() => {
        return () => {
            if (photoPreview) {
                URL.revokeObjectURL(photoPreview.url);
            }
        };
    }, [photoPreview]);

    const handleBeginStatusUpdate = (report: ReportResponse) => {
        const selectedStatus = statusSelections[report.id] ?? report.status;
        if (selectedStatus === report.status) {
            setActionMessage(null);
            setError('Choose a different status before updating.');
            return;
        }
        setError(null);
        setActionMessage(null);
        setEditingUpdate({ report, targetStatus: selectedStatus });
        setReviewNotesDraft(report.reviewNotes || '');
    };

    const handleCancelStatusUpdate = () => {
        if (submittingId !== null) return;
        setEditingUpdate(null);
        setReviewNotesDraft('');
        setError(null);
    };

    const handleConfirmStatusUpdate = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!editingUpdate || submittingId !== null) return;

        const trimmedNotes = reviewNotesDraft.trim();
        if (trimmedNotes.length > MAX_REVIEW_NOTES_LENGTH) {
            setError(`Review notes must not exceed ${MAX_REVIEW_NOTES_LENGTH} characters.`);
            return;
        }

        try {
            setSubmittingId(editingUpdate.report.id);
            setError(null);
            setActionMessage(null);
            await updateAdminReportStatus(
                editingUpdate.report.id,
                editingUpdate.targetStatus,
                trimmedNotes ? trimmedNotes : undefined
            );
            const updatedId = editingUpdate.report.id;
            const updatedStatus = editingUpdate.targetStatus;
            setEditingUpdate(null);
            setReviewNotesDraft('');
            setActionMessage(`Report #${updatedId} updated to ${updatedStatus}.`);
            await fetchReports();
        } catch (err: any) {
            setError('Failed to update status: ' + (err?.message || 'Unknown error'));
        } finally {
            setSubmittingId(null);
        }
    };

    const handleViewPhoto = async (reportId: number) => {
        try {
            setPhotoLoadingId(reportId);
            setError(null);
            const blob = await getAdminReportPhoto(reportId);
            const objectUrl = URL.createObjectURL(blob);
            setPhotoPreview((prev) => {
                if (prev) URL.revokeObjectURL(prev.url);
                return { reportId, url: objectUrl };
            });
        } catch (err: any) {
            setError(err.message || 'Failed to load report photo');
        } finally {
            setPhotoLoadingId(null);
        }
    };

    return (
        <div style={{ maxWidth: '1000px', margin: '0 auto' }}>
            <h1 style={{ marginBottom: '2rem' }}>Consumer Reports</h1>
            
            {error && (
                <div style={{ marginBottom: '1rem' }}>
                    <Alert type="error" message={error} />
                </div>
            )}
            {actionMessage && (
                <div style={{ marginBottom: '1rem' }}>
                    <Alert type="success" message={actionMessage} />
                </div>
            )}

            {editingUpdate && (
                <Card style={{ marginBottom: '1.5rem' }}>
                    <form onSubmit={(e) => void handleConfirmStatusUpdate(e)}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.75rem' }}>
                            <strong>Update Report #{editingUpdate.report.id} ({editingUpdate.report.packageId})</strong>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                                <StatusBadge status={editingUpdate.report.status} type={getStatusBadgeType(editingUpdate.report.status)} />
                                <span style={{ color: 'var(--text-tertiary)' }}>&rarr;</span>
                                <StatusBadge status={editingUpdate.targetStatus} type={getStatusBadgeType(editingUpdate.targetStatus)} />
                            </div>
                        </div>
                        <label
                            htmlFor="admin-review-notes"
                            style={{ display: 'block', fontWeight: 600, fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '0.4rem' }}
                        >
                            Review Notes (optional, max {MAX_REVIEW_NOTES_LENGTH} characters)
                        </label>
                        <textarea
                            id="admin-review-notes"
                            rows={3}
                            maxLength={MAX_REVIEW_NOTES_LENGTH}
                            value={reviewNotesDraft}
                            onChange={(e) => setReviewNotesDraft(e.target.value)}
                            disabled={submittingId !== null}
                            placeholder="Enter optional compliance or review notes..."
                            style={{
                                width: '100%',
                                padding: '0.75rem',
                                borderRadius: '8px',
                                border: '1px solid var(--border-light)',
                                background: 'var(--glass-bg-inner)',
                                color: 'var(--text-primary)',
                                fontFamily: 'inherit',
                                boxSizing: 'border-box',
                            }}
                        />
                        <div style={{ display: 'flex', gap: '0.75rem', marginTop: '0.75rem', flexWrap: 'wrap' }}>
                            <Button
                                type="submit"
                                isLoading={submittingId === editingUpdate.report.id}
                                disabled={submittingId !== null}
                                style={{ width: 'auto' }}
                            >
                                Confirm Update
                            </Button>
                            <Button
                                type="button"
                                variant="secondary"
                                disabled={submittingId !== null}
                                onClick={handleCancelStatusUpdate}
                                style={{ width: 'auto' }}
                            >
                                Cancel
                            </Button>
                        </div>
                    </form>
                </Card>
            )}
            
            {loading ? (
                <div>Loading reports...</div>
            ) : (
                <div style={{ background: 'var(--bg-secondary)', borderRadius: '8px', overflow: 'hidden', border: '1px solid var(--border-light)' }}>
                    <table style={{ width: '100%', borderCollapse: 'collapse' }}>
                        <thead style={{ background: 'var(--bg-tertiary)', borderBottom: '1px solid var(--border-light)' }}>
                            <tr>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>ID</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Package ID</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Reason</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Status</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Date</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Actions</th>
                            </tr>
                        </thead>
                        <tbody>
                            {reports.map((report) => {
                                const selectedStatus = statusSelections[report.id] ?? report.status;
                                return (
                                    <tr key={report.id} style={{ borderBottom: '1px solid var(--border-light)' }}>
                                        <td style={{ padding: '1rem' }}>{report.id}</td>
                                        <td style={{ padding: '1rem' }}>{report.packageId}</td>
                                        <td style={{ padding: '1rem' }}>{report.reason}</td>
                                        <td style={{ padding: '1rem' }}>
                                            <StatusBadge status={report.status} type={getStatusBadgeType(report.status)} />
                                        </td>
                                        <td style={{ padding: '1rem' }}>{new Date(report.createdAt).toLocaleDateString()}</td>
                                        <td style={{ padding: '1rem', display: 'flex', gap: '0.5rem', alignItems: 'center', flexWrap: 'wrap' }}>
                                            <select
                                                aria-label={`Status for report ${report.id}`}
                                                value={selectedStatus}
                                                disabled={submittingId !== null}
                                                onChange={(e) =>
                                                    setStatusSelections((prev) => ({
                                                        ...prev,
                                                        [report.id]: e.target.value as ReportStatus,
                                                    }))
                                                }
                                                style={{
                                                    padding: '0.35rem 0.5rem',
                                                    borderRadius: '6px',
                                                    border: '1px solid rgba(255, 255, 255, 0.14)',
                                                    background: 'rgba(255, 255, 255, 0.12)',
                                                    color: 'var(--text-primary)',
                                                    fontSize: '0.85rem',
                                                    cursor: 'pointer',
                                                }}
                                            >
                                                {BACKEND_REPORT_STATUSES.map((statusOption) => (
                                                    <option
                                                        key={statusOption}
                                                        value={statusOption}
                                                        style={{ background: '#1a1a1c', color: '#eef0f4' }}
                                                    >
                                                        {statusOption}
                                                    </option>
                                                ))}
                                            </select>
                                            <button 
                                                type="button"
                                                disabled={submittingId !== null}
                                                onClick={() => handleBeginStatusUpdate(report)}
                                                style={{ padding: '0.35rem 0.65rem', cursor: submittingId !== null ? 'not-allowed' : 'pointer', opacity: submittingId !== null ? 0.6 : 1, background: 'var(--primary)', color: 'white', border: 'none', borderRadius: '6px' }}
                                            >
                                                Update Status
                                            </button>
                                            {report.hasPhoto && (
                                                <button
                                                    type="button"
                                                    onClick={() => void handleViewPhoto(report.id)}
                                                    disabled={photoLoadingId === report.id}
                                                    style={{ padding: '0.25rem 0.5rem', cursor: 'pointer', background: 'var(--bg-tertiary)', color: 'var(--text-primary)', border: '1px solid var(--border-light)', borderRadius: '4px' }}
                                                >
                                                    {photoLoadingId === report.id ? 'Loading...' : 'View Photo'}
                                                </button>
                                            )}
                                        </td>
                                    </tr>
                                );
                            })}
                            {reports.length === 0 && (
                                <tr>
                                    <td colSpan={6} style={{ padding: '2rem', textAlign: 'center', color: 'var(--text-tertiary)' }}>
                                        No reports found.
                                    </td>
                                </tr>
                            )}
                        </tbody>
                    </table>
                </div>
            )}

            {photoPreview && (
                <div style={{ marginTop: '1.5rem', padding: '1.25rem', background: 'var(--bg-secondary)', borderRadius: '8px', border: '1px solid var(--border-light)' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.75rem' }}>
                        <strong>Evidence Photo for Report #{photoPreview.reportId}</strong>
                        <button
                            type="button"
                            onClick={() => setPhotoPreview(null)}
                            style={{ padding: '0.25rem 0.6rem', cursor: 'pointer', background: 'var(--bg-tertiary)', color: 'var(--text-primary)', border: '1px solid var(--border-light)', borderRadius: '4px' }}
                        >
                            Close
                        </button>
                    </div>
                    <img
                        src={photoPreview.url}
                        alt={`Report ${photoPreview.reportId} evidence`}
                        style={{ maxWidth: '100%', maxHeight: '420px', borderRadius: '6px', border: '1px solid var(--border-light)' }}
                    />
                </div>
            )}
        </div>
    );
};