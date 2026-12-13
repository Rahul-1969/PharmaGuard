import React, { useState, useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';
import { StatusBadge } from '../components/ui/StatusBadge';
import { useAuth } from '../hooks/useAuth';
import { consumerVerifyPackage } from '../api/client';

export const getProvenanceProps = (status: string) => {
    if (status === 'VERIFIED') return { type: 'success' as const, bg: 'var(--success-bg)', border: 'var(--success)' };
    if (status === 'NOT_CHECKED') return { type: 'neutral' as const, bg: 'var(--bg-tertiary)', border: 'var(--text-tertiary)' };
    return { type: 'warning' as const, bg: 'var(--warning-bg)', border: 'var(--warning)' };
};

export const getExpiryProps = (status: string) => {
    if (status === 'VALID') return { type: 'success' as const, bg: 'var(--success-bg)', border: 'var(--success)' };
    return { type: 'danger' as const, bg: 'var(--danger-bg)', border: 'var(--danger)' };
};

export const getRecallProps = (status: string) => {
    if (status === 'NOT_RECALLED') return { type: 'success' as const, bg: 'var(--success-bg)', border: 'var(--success)' };
    if (status === 'BLOCKED') return { type: 'danger' as const, bg: 'var(--danger-bg)', border: 'var(--danger)', message: 'This package has been blocked.' };
    return { type: 'danger' as const, bg: 'var(--danger-bg)', border: 'var(--danger)', message: 'Do not sell/use. Package RECALLED.' };
};

export const PackageVerify: React.FC = () => {
    const location = useLocation();
    const navigate = useNavigate();

    const { user } = useAuth();
    const [packageId, setPackageId] = useState('');
    const [result, setResult] = useState<any>(null);
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);

    useEffect(() => {
        const queryParams = new URLSearchParams(location.search);
        const pkgId = queryParams.get('packageId');
        if (pkgId) {
            setPackageId(pkgId);
        }
    }, [location]);

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!packageId) return;

        setError(null);
        setResult(null);
        setLoading(true);
        try {
            let data;
            if (user && user.role === 'CONSUMER') {
                data = await consumerVerifyPackage(packageId);
            } else {
                const queryParams = new URLSearchParams(location.search);
                const party = queryParams.get('party');
                const partyParam = party ? `?verifyingParty=${encodeURIComponent(party)}` : '';
                const baseUrl = import.meta.env.VITE_API_BASE_URL || '';
                const res = await fetch(`${baseUrl}/api/public/verify/${encodeURIComponent(packageId)}${partyParam}`);

                if (!res.ok) {
                    const text = await res.text();
                    throw new Error(text || 'Verification failed');
                }
                data = await res.json();
            }
            setResult(data);
        } catch (err: any) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    };

    const handleReportClick = () => {
        let reasonParam = '';
        if (result && result.anomalyFlag && result.anomalyFlag !== 'NONE') {
            const flag = result.anomalyFlag;
            let mappedReason = 'OTHER';
            if (flag === 'PROVENANCE_CONFLICT' || flag === 'SOLD_RESCAN') {
                mappedReason = 'PROVENANCE_MISMATCH';
            } else if (flag === 'RECALL_OR_EXPIRY') {
                mappedReason = (result.recallStatus === 'RECALLED' || result.recallStatus === 'BLOCKED') 
                    ? 'RECALLED_BUT_AVAILABLE' 
                    : 'EXPIRED_BUT_SOLD';
            }
            reasonParam = `&reason=${mappedReason}`;
        }
        navigate(`/report?packageId=${encodeURIComponent(packageId)}${reasonParam}`);
    };

    return (
        <div style={{ maxWidth: '800px', margin: '0 auto' }}>
            <div style={{ marginBottom: '2rem', textAlign: 'center' }}>
                <h1 style={{ fontSize: '2.5rem', marginBottom: '0.5rem' }}>Verify Package</h1>
                <p style={{ color: 'var(--text-secondary)' }}>Cryptographically verify authenticity, provenance, expiry, and recall status.</p>
            </div>

            <Card style={{ marginBottom: '2rem' }}>
                <form onSubmit={handleSubmit} style={{ display: 'flex', gap: '1rem', alignItems: 'flex-start' }}>
                    <div style={{ flex: 1 }}>
                        <Input 
                            label="Package ID" 
                            type="text" 
                            value={packageId} 
                            onChange={(e) => setPackageId(e.target.value)} 
                            required 
                            placeholder="e.g. PKG-001" 
                            style={{ marginBottom: 0 }}
                        />
                    </div>
                    <div style={{ marginTop: '1.6rem' }}>
                        <Button type="submit" variant="primary" isLoading={loading} style={{ width: 'auto' }}>
                            {loading ? 'Verifying...' : 'Verify Authenticity'}
                        </Button>
                    </div>
                </form>
                {(!user || user.role !== 'CONSUMER') && (
                    <div style={{ marginTop: '1rem', fontSize: '0.85rem', color: 'var(--text-secondary)', textAlign: 'center' }}>
                        Want to save your scan history? <button onClick={() => navigate('/consumer/login')} style={{ background: 'none', border: 'none', color: 'var(--accent-primary)', cursor: 'pointer', padding: 0, fontSize: '0.85rem', textDecoration: 'underline' }}>Log in as a consumer</button>
                    </div>
                )}
            </Card>

            {error && <Alert type="error" message={error} />}

            {result && (
                <Card style={{ padding: '0', overflow: 'hidden' }}>
                    <div style={{ background: 'var(--bg-tertiary)', padding: '2rem', borderBottom: '1px solid var(--border-light)' }}>
                        <h2 style={{ margin: '0 0 1.5rem 0', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                            Verification Receipt
                        </h2>

                        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '1.5rem' }}>
                            
                            {/* Provenance Card */}
                            <div style={{ padding: '1.5rem', background: 'var(--bg-secondary)', borderRadius: '12px', borderLeft: `4px solid ${getProvenanceProps(result.provenanceStatus).border}`, boxShadow: 'var(--shadow-sm)' }}>
                                <div style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '0.75rem', fontWeight: 600, textTransform: 'uppercase' }}>Provenance</div>
                                <StatusBadge status={result.provenanceStatus} type={getProvenanceProps(result.provenanceStatus).type} />
                                {result.provenanceStatus === 'PROVENANCE_CONFLICT' && (
                                    <p style={{ fontSize: '0.8rem', marginTop: '1rem', color: 'var(--text-secondary)', lineHeight: 1.4 }}>Note: This indicates a possible digital identity/provenance inconsistency, NOT confirmed counterfeiting.</p>
                                )}
                                {result.provenanceStatus === 'NOT_CHECKED' && (
                                    <p style={{ fontSize: '0.8rem', marginTop: '1rem', color: 'var(--text-secondary)', lineHeight: 1.4 }}>Current recorded custodian:<br/><strong style={{ color: 'var(--text-primary)' }}>{result.recordedOwner}</strong></p>
                                )}
                            </div>

                            {/* Expiry Card */}
                            <div style={{ padding: '1.5rem', background: 'var(--bg-secondary)', borderRadius: '12px', borderLeft: `4px solid ${getExpiryProps(result.expiryStatus).border}`, boxShadow: 'var(--shadow-sm)' }}>
                                <div style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '0.75rem', fontWeight: 600, textTransform: 'uppercase' }}>Expiry Status</div>
                                <StatusBadge status={result.expiryStatus} type={getExpiryProps(result.expiryStatus).type} />
                            </div>

                            {/* Recall Card */}
                            <div style={{ padding: '1.5rem', background: 'var(--bg-secondary)', borderRadius: '12px', borderLeft: `4px solid ${getRecallProps(result.recallStatus).border}`, boxShadow: 'var(--shadow-sm)' }}>
                                <div style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '0.75rem', fontWeight: 600, textTransform: 'uppercase' }}>Recall Status</div>
                                <StatusBadge status={result.recallStatus} type={getRecallProps(result.recallStatus).type} />
                                {result.recallStatus !== 'NOT_RECALLED' && (
                                    <p style={{ fontSize: '0.8rem', marginTop: '1rem', color: 'var(--danger)', fontWeight: 'bold' }}>{getRecallProps(result.recallStatus).message}</p>
                                )}
                            </div>

                        </div>
                    </div>

                    <div style={{ padding: '2rem' }}>
                        {result.anomalyFlag && result.anomalyFlag !== 'NONE' && (
                            <div style={{ marginBottom: '1.5rem' }}>
                                <Alert type="warning" message={`This package verification shows an unusual pattern. ${result.anomalyReason || ''}`} />
                            </div>
                        )}
                        <div style={{
                            padding: '1.5rem',
                            background: 'var(--danger-bg)',
                            border: '1px solid rgba(239,68,68,0.3)',
                            borderRadius: '12px',
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'space-between',
                            gap: '1rem',
                            flexWrap: 'wrap',
                        }}>
                            <div>
                                <div style={{ fontWeight: 700, color: 'var(--danger)', marginBottom: '0.2rem', fontSize: '1.1rem' }}>
                                    Something look wrong?
                                </div>
                                <div style={{ fontSize: '0.9rem', color: 'var(--text-secondary)' }}>
                                    If this package appears suspicious, you can report it anonymously.
                                </div>
                            </div>
                            <Button variant="danger" onClick={handleReportClick} style={{ width: 'auto' }}>
                                Report Suspicious Package
                            </Button>
                        </div>
                    </div>
                </Card>
            )}
        </div>
    );
};

