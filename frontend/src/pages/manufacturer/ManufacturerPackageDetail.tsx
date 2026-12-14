import React, { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { getManufacturerPackageDetail } from '../../api/client';
import { Card } from '../../components/ui/Card';
import { Alert } from '../../components/ui/Alert';
import { StatusBadge } from '../../components/ui/StatusBadge';

export const ManufacturerPackageDetail: React.FC = () => {
    const { packageId } = useParams<{ packageId: string }>();
    const [detail, setDetail] = useState<any>(null);
    const [error, setError] = useState('');

    useEffect(() => {
        if (packageId) {
            getManufacturerPackageDetail(packageId)
                .then(setDetail)
                .catch(err => setError(err.message || 'Failed to load package details.'));
        }
    }, [packageId]);

    if (error) {
        return (
            <div style={{ maxWidth: '800px', margin: '0 auto' }}>
                <Link to="/manufacturer/dashboard" style={{ display: 'inline-block', marginBottom: '1rem' }}>&larr; Back to Dashboard</Link>
                <Alert type="error" message={error} />
            </div>
        );
    }
    if (!detail) {
        return <div style={{ maxWidth: '800px', margin: '0 auto', color: 'var(--text-secondary)' }}>Loading package details...</div>;
    }

    return (
        <div style={{ maxWidth: '800px', margin: '0 auto' }}>
            <Link to="/manufacturer/dashboard" style={{ display: 'inline-block', marginBottom: '1rem' }}>&larr; Back to Dashboard</Link>
            <h1 style={{ fontSize: '2rem', marginBottom: '1.5rem' }}>Package Details: {detail.packageId}</h1>

            <Card>
                <h2 style={{ fontSize: '1.2rem', marginBottom: '1rem' }}>Index Data</h2>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '1rem', marginBottom: '1.5rem' }}>
                    <div><span style={{ color: 'var(--text-tertiary)' }}>Product ID:</span> <strong>{detail.productId}</strong></div>
                    <div><span style={{ color: 'var(--text-tertiary)' }}>Batch ID:</span> <strong>{detail.batchId}</strong></div>
                    <div><span style={{ color: 'var(--text-tertiary)' }}>Cached State:</span> <StatusBadge status={detail.lastKnownState || 'UNKNOWN'} type="neutral" /></div>
                    <div><span style={{ color: 'var(--text-tertiary)' }}>Created At:</span> {new Date(detail.createdAt).toLocaleString()}</div>
                </div>

                <h2 style={{ fontSize: '1.2rem', marginBottom: '1rem', paddingTop: '1rem', borderTop: '1px solid var(--border-light)' }}>Live Fabric State</h2>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '1rem' }}>
                    <div><span style={{ color: 'var(--text-tertiary)' }}>Current State:</span> <StatusBadge status={detail.currentState || 'UNAVAILABLE'} type="neutral" /></div>
                    <div><span style={{ color: 'var(--text-tertiary)' }}>Current Owner:</span> <strong>{detail.currentOwner || 'Unavailable'}</strong></div>
                </div>

                {detail.anomalyFlag && (
                    <div style={{ marginTop: '1.5rem' }}>
                        <Alert type="warning" message={`Unusual verification pattern detected: ${detail.anomalyReason || detail.anomalyFlag}`} />
                    </div>
                )}
            </Card>
        </div>
    );
};
