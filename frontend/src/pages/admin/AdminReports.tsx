import React, { useEffect, useState } from 'react';
import { getAdminReportPhoto, getAdminReports, updateAdminReportStatus } from '../../api/client';
import type { ReportResponse, ReportStatus } from '../../types/report';

const BACKEND_REPORT_STATUSES: ReportStatus[] = [
    'SUBMITTED',
    'UNDER_REVIEW',
    'ESCALATED_TO_AUTHORITY',
    'RESOLVED',
    'REJECTED',
];

const getStatusBadgeColors = (status: ReportStatus) => {
    switch (status) {
        case 'RESOLVED':
            return { background: '#dcfce7', color: '#166534' };
        case 'UNDER_REVIEW':
            return { background: '#fef3c7', color: '#92400e' };
        case 'ESCALATED_TO_AUTHORITY':
            return { background: '#fee2e2', color: '#991b1b' };
        case 'REJECTED':
            return { background: '#f1f5f9', color: '#334155' };
        default:
            return { background: '#e0f2fe', color: '#075985' };
    }
};

export const AdminReports: React.FC = () => {
    const [reports, setReports] = useState<ReportResponse[]>([]);
    const [statusSelections, setStatusSelections] = useState<Record<number, ReportStatus>>({});
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [photoPreview, setPhotoPreview] = useState<{ reportId: number; url: string } | null>(null);
    const [photoLoadingId, setPhotoLoadingId] = useState<number | null>(null);

    const fetchReports = async () => {
        try {
            setLoading(true);
            const data = await getAdminReports();
            setReports(data);
            const initialSelections: Record<number, ReportStatus> = {};
            for (const report of data) {
                initialSelections[report.id] = report.status;
            }
            setStatusSelections(initialSelections);
            setError(null);
        } catch (err: any) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        void fetchReports();
    }, []);

    useEffect(() => {
        return () => {
            if (photoPreview) {
                URL.revokeObjectURL(photoPreview.url);
            }
        };
    }, [photoPreview]);

    const handleUpdateStatus = async (report: ReportResponse) => {
        const selectedStatus = statusSelections[report.id] ?? report.status;
        if (selectedStatus === report.status) {
            alert('Choose a different status before updating.');
            return;
        }

        const reviewNotes = prompt('Enter optional review notes:', report.reviewNotes || '') ?? undefined;

        try {
            await updateAdminReportStatus(report.id, selectedStatus, reviewNotes);
            await fetchReports();
        } catch (err: any) {
            alert('Failed to update status: ' + err.message);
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
            
            {error && <div style={{ color: '#f87171', marginBottom: '1rem' }}>{error}</div>}
            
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
                                const badgeColors = getStatusBadgeColors(report.status);
                                const selectedStatus = statusSelections[report.id] ?? report.status;
                                return (
                                    <tr key={report.id} style={{ borderBottom: '1px solid var(--border-light)' }}>
                                        <td style={{ padding: '1rem' }}>{report.id}</td>
                                        <td style={{ padding: '1rem' }}>{report.packageId}</td>
                                        <td style={{ padding: '1rem' }}>{report.reason}</td>
                                        <td style={{ padding: '1rem' }}>
                                            <span style={{
                                                padding: '0.25rem 0.5rem',
                                                borderRadius: '8px',
                                                fontSize: '0.85rem',
                                                fontWeight: 600,
                                                background: badgeColors.background,
                                                color: badgeColors.color
                                            }}>
                                                {report.status}
                                            </span>
                                        </td>
                                        <td style={{ padding: '1rem' }}>{new Date(report.createdAt).toLocaleDateString()}</td>
                                        <td style={{ padding: '1rem', display: 'flex', gap: '0.5rem', alignItems: 'center', flexWrap: 'wrap' }}>
                                            <select
                                                aria-label={`Status for report ${report.id}`}
                                                value={selectedStatus}
                                                onChange={(e) =>
                                                    setStatusSelections((prev) => ({
                                                        ...prev,
                                                        [report.id]: e.target.value as ReportStatus,
                                                    }))
                                                }
                                                style={{
                                                    padding: '0.25rem 0.4rem',
                                                    borderRadius: '4px',
                                                    border: '1px solid var(--border-light)',
                                                    background: 'var(--bg-tertiary)',
                                                    color: 'var(--text-primary)',
                                                    fontSize: '0.85rem',
                                                }}
                                            >
                                                {BACKEND_REPORT_STATUSES.map((statusOption) => (
                                                    <option key={statusOption} value={statusOption}>
                                                        {statusOption}
                                                    </option>
                                                ))}
                                            </select>
                                            <button 
                                                onClick={() => void handleUpdateStatus(report)}
                                                style={{ padding: '0.25rem 0.5rem', cursor: 'pointer', background: 'var(--primary)', color: 'white', border: 'none', borderRadius: '4px' }}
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