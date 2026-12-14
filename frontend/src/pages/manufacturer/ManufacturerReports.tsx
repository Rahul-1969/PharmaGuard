import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getManufacturerReports } from '../../api/client';
import { Card } from '../../components/ui/Card';
import { Alert } from '../../components/ui/Alert';
import { StatusBadge } from '../../components/ui/StatusBadge';

export const ManufacturerReports: React.FC = () => {
    const [reports, setReports] = useState<any[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        getManufacturerReports()
            .then((data) => {
                setReports(data);
                setError(null);
            })
            .catch((err: any) => setError(err.message || 'Failed to load package complaints.'))
            .finally(() => setLoading(false));
    }, []);

    if (loading) {
        return <div style={{ maxWidth: '1000px', margin: '0 auto', color: 'var(--text-secondary)' }}>Loading package complaints...</div>;
    }

    return (
        <div style={{ maxWidth: '1000px', margin: '0 auto' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '2rem', flexWrap: 'wrap', gap: '1rem' }}>
                <h1 style={{ fontSize: '2rem', marginBottom: 0 }}>Package Complaints</h1>
                <Link to="/manufacturer/dashboard">&larr; Back to Dashboard</Link>
            </div>

            {error && (
                <div style={{ marginBottom: '1.25rem' }}>
                    <Alert type="error" message={error} />
                </div>
            )}

            <Card style={{ padding: 0, overflowX: 'auto' }}>
                <table style={{ width: '100%', borderCollapse: 'collapse' }}>
                    <thead style={{ background: 'var(--bg-tertiary)', borderBottom: '1px solid var(--border-light)' }}>
                        <tr>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Report ID</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Package ID</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Reason</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Status</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Date</th>
                        </tr>
                    </thead>
                    <tbody>
                        {reports.map((report) => (
                            <tr key={report.id} style={{ borderBottom: '1px solid var(--border-light)' }}>
                                <td style={{ padding: '1rem' }}>{report.id}</td>
                                <td style={{ padding: '1rem', fontWeight: 600 }}>{report.packageId}</td>
                                <td style={{ padding: '1rem' }}>{report.reason}</td>
                                <td style={{ padding: '1rem' }}>
                                    <StatusBadge status={report.status} type="neutral" />
                                </td>
                                <td style={{ padding: '1rem', color: 'var(--text-secondary)' }}>{new Date(report.createdAt).toLocaleString()}</td>
                            </tr>
                        ))}
                        {!error && reports.length === 0 && (
                            <tr>
                                <td colSpan={5} style={{ padding: '2rem', textAlign: 'center', color: 'var(--text-tertiary)' }}>
                                    No complaints filed against your packages.
                                </td>
                            </tr>
                        )}
                    </tbody>
                </table>
            </Card>
        </div>
    );
};
