import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getManufacturerPackages } from '../../api/client';
import { Card } from '../../components/ui/Card';
import { Alert } from '../../components/ui/Alert';
import { StatusBadge } from '../../components/ui/StatusBadge';

export const ManufacturerDashboard: React.FC = () => {
    const [packages, setPackages] = useState<any[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        getManufacturerPackages()
            .then((data) => {
                setPackages(data);
                setError(null);
            })
            .catch((err: any) => setError(err.message || 'Failed to load packages.'))
            .finally(() => setLoading(false));
    }, []);

    if (loading) {
        return <div style={{ maxWidth: '1000px', margin: '0 auto', color: 'var(--text-secondary)' }}>Loading manufacturer packages...</div>;
    }

    return (
        <div style={{ maxWidth: '1000px', margin: '0 auto' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '2rem', flexWrap: 'wrap', gap: '1rem' }}>
                <div>
                    <h1 style={{ fontSize: '2rem', marginBottom: '0.25rem' }}>Manufacturer Dashboard</h1>
                    <p style={{ color: 'var(--text-secondary)', marginBottom: 0 }}>Packages indexed for your approved organization.</p>
                </div>
                <div style={{ display: 'flex', gap: '1rem' }}>
                    <Link to="/manufacturer/reports">View Complaints</Link>
                    <Link to="/package/create">Create Package</Link>
                </div>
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
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Package ID</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Product ID</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Batch ID</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Last Known State</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Created Date</th>
                            <th style={{ padding: '1rem', textAlign: 'left' }}>Action</th>
                        </tr>
                    </thead>
                    <tbody>
                        {packages.map((pkg) => (
                            <tr key={pkg.packageId} style={{ borderBottom: '1px solid var(--border-light)' }}>
                                <td style={{ padding: '1rem', fontWeight: 600 }}>{pkg.packageId}</td>
                                <td style={{ padding: '1rem' }}>{pkg.productId}</td>
                                <td style={{ padding: '1rem' }}>{pkg.batchId}</td>
                                <td style={{ padding: '1rem' }}>
                                    <StatusBadge status={pkg.lastKnownState || 'UNKNOWN'} type="neutral" />
                                </td>
                                <td style={{ padding: '1rem', color: 'var(--text-secondary)' }}>{new Date(pkg.createdAt).toLocaleString()}</td>
                                <td style={{ padding: '1rem' }}>
                                    <Link to={`/manufacturer/packages/${encodeURIComponent(pkg.packageId)}`}>
                                        Details
                                    </Link>
                                </td>
                            </tr>
                        ))}
                        {!error && packages.length === 0 && (
                            <tr>
                                <td colSpan={6} style={{ padding: '2rem', textAlign: 'center', color: 'var(--text-tertiary)' }}>
                                    No packages registered for this organization yet.
                                </td>
                            </tr>
                        )}
                    </tbody>
                </table>
            </Card>
        </div>
    );
};
