import React, { useState } from 'react';
import { queryPackage, verifyPackage } from '../../api/client';

export const AdminAudit: React.FC = () => {
    const [packageId, setPackageId] = useState('');
    const [auditData, setAuditData] = useState<any>(null);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const handleAudit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!packageId) return;

        setLoading(true);
        setError(null);
        setAuditData(null);

        try {
            // Use existing chaincode endpoints for comprehensive audit
            const [queryResult, verifyResult] = await Promise.all([
                queryPackage(packageId),
                verifyPackage(packageId, 'ADMIN_AUDIT')
            ]);
            
            setAuditData({
                query: queryResult,
                verify: verifyResult
            });
        } catch (err: any) {
            setError(err.message || 'Audit failed');
        } finally {
            setLoading(false);
        }
    };

    return (
        <div style={{ maxWidth: '800px', margin: '0 auto' }}>
            <h1 style={{ marginBottom: '2rem' }}>Provenance Audit</h1>
            
            <form onSubmit={handleAudit} style={{ marginBottom: '2rem', display: 'flex', gap: '1rem' }}>
                <input 
                    type="text" 
                    value={packageId}
                    onChange={(e) => setPackageId(e.target.value)}
                    placeholder="Enter Package ID (e.g. PKG-001)"
                    style={{
                        flex: 1,
                        padding: '0.75rem',
                        borderRadius: '4px',
                        border: '1px solid var(--border-light)',
                        background: 'var(--glass-bg-inner)',
                        color: 'var(--text-primary)'
                    }}
                />
                <button 
                    type="submit"
                    disabled={loading}
                    style={{ padding: '0.75rem 1.5rem', background: 'var(--primary)', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}
                >
                    {loading ? 'Auditing...' : 'Run Audit'}
                </button>
            </form>

            {error && <div style={{ color: 'var(--danger)', marginBottom: '1rem' }}>{error}</div>}

            {auditData && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                    <div style={{ background: 'var(--bg-secondary)', padding: '1.5rem', borderRadius: '8px', border: '1px solid var(--border-light)' }}>
                        <h2 style={{ fontSize: '1.25rem', marginBottom: '1rem' }}>Verification Result</h2>
                        <pre style={{ background: 'var(--glass-bg-inner)', color: 'var(--text-primary)', border: '1px solid var(--border-light)', padding: '1rem', borderRadius: '4px', overflowX: 'auto', fontSize: '0.875rem', margin: 0 }}>
                            {JSON.stringify(auditData.verify, null, 2)}
                        </pre>
                    </div>

                    <div style={{ background: 'var(--bg-secondary)', padding: '1.5rem', borderRadius: '8px', border: '1px solid var(--border-light)' }}>
                        <h2 style={{ fontSize: '1.25rem', marginBottom: '1rem' }}>Full Package State</h2>
                        <pre style={{ background: 'var(--glass-bg-inner)', color: 'var(--text-primary)', border: '1px solid var(--border-light)', padding: '1rem', borderRadius: '4px', overflowX: 'auto', fontSize: '0.875rem', margin: 0 }}>
                            {JSON.stringify(auditData.query, null, 2)}
                        </pre>
                    </div>
                </div>
            )}
        </div>
    );
};
