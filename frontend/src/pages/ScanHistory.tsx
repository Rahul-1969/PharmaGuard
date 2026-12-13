import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { getScanHistory } from '../api/client';
import type { ConsumerScanHistory } from '../types/scanHistory';
import { Card } from '../components/ui/Card';
import { StatusBadge } from '../components/ui/StatusBadge';
import { getProvenanceProps, getExpiryProps, getRecallProps } from './PackageVerify';
import { Alert } from '../components/ui/Alert';
import { Icon } from '../components/ui/Icon';

export const getAnomalyProps = (flag: string) => {
    if (!flag || flag === 'NONE') return { type: 'success' as const };
    return { type: 'warning' as const };
};

export const ScanHistory: React.FC = () => {
    const [history, setHistory] = useState<ConsumerScanHistory[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const navigate = useNavigate();

    useEffect(() => {
        const fetchHistory = async () => {
            try {
                const data = await getScanHistory();
                setHistory(data);
            } catch (err: any) {
                setError(err.message || 'Failed to load scan history');
            } finally {
                setLoading(false);
            }
        };

        fetchHistory();
    }, []);

    if (loading) {
        return (
            <div style={{ maxWidth: '800px', margin: '4rem auto', padding: '0 1rem' }}>
                <Card>Loading scan history...</Card>
            </div>
        );
    }

    if (error) {
        return (
            <div style={{ maxWidth: '800px', margin: '4rem auto', padding: '0 1rem' }}>
                <Alert type="error" message={error} />
            </div>
        );
    }

    return (
        <div style={{ maxWidth: '800px', margin: '4rem auto', padding: '0 1rem' }}>
            <h1 style={{ marginBottom: '2rem', fontSize: '2rem', fontWeight: 600 }}>Your Scan History</h1>
            
            {history.length === 0 ? (
                <Card>
                    <p style={{ color: 'var(--text-secondary)', margin: 0, textAlign: 'center' }}>
                        You haven't scanned any packages yet.
                    </p>
                </Card>
            ) : (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                    {history.map((scan) => (
                        <Card key={scan.id} style={{ padding: '1.5rem', cursor: 'pointer', transition: 'transform 0.2s, box-shadow 0.2s' }} onClick={() => navigate(`/packages/verify?packageId=${encodeURIComponent(scan.packageId)}`)}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '1rem', flexWrap: 'wrap', gap: '1rem' }}>
                                <div>
                                    <h3 style={{ margin: '0 0 0.5rem 0', fontSize: '1.2rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                                        <Icon name="package" size={20} /> Package {scan.packageId}
                                    </h3>
                                    <div style={{ fontSize: '0.9rem', color: 'var(--text-secondary)' }}>
                                        Scanned on: {new Date(scan.scannedAt).toLocaleString()}
                                    </div>
                                </div>
                            </div>
                            
                            <div style={{ display: 'flex', gap: '1rem', flexWrap: 'wrap' }}>
                                <StatusBadge status={scan.provenanceStatus} type={getProvenanceProps(scan.provenanceStatus).type} />
                                <StatusBadge status={scan.expiryStatus} type={getExpiryProps(scan.expiryStatus).type} />
                                <StatusBadge status={scan.recallStatus} type={getRecallProps(scan.recallStatus).type} />
                                {scan.anomalyFlag && scan.anomalyFlag !== 'NONE' && (
                                    <StatusBadge status={scan.anomalyFlag} type={getAnomalyProps(scan.anomalyFlag).type} />
                                )}
                            </div>
                        </Card>
                    ))}
                </div>
            )}
        </div>
    );
};
