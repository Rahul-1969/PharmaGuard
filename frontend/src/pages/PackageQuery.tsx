import React, { useState } from 'react';
import { queryPackage } from '../api/client';
import type { PackageData } from '../types/package';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';
import { StatusBadge } from '../components/ui/StatusBadge';

export const PackageQuery: React.FC = () => {
    const [packageId, setPackageId] = useState('');
    const [result, setResult] = useState<PackageData | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        setError(null);
        setResult(null);
        setLoading(true);
        try {
            const res = await queryPackage(packageId);
            setResult(res);
        } catch (err: any) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    };

    return (
        <div style={{ maxWidth: '800px', margin: '0 auto' }}>
            <div style={{ marginBottom: '2rem' }}>
                <h1 style={{ fontSize: '2rem', marginBottom: '0.5rem' }}>Query Package</h1>
                <p style={{ color: 'var(--text-secondary)' }}>View the complete history and current status of a package.</p>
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
                        <Button type="submit" isLoading={loading} style={{ width: 'auto' }}>
                            {loading ? 'Querying...' : 'Search'}
                        </Button>
                    </div>
                </form>
            </Card>

            {error && <Alert type="error" message={error} />}

            {result && (() => {
                const packageState = result.currentState || result.state || 'UNKNOWN';
                const badgeType =
                    packageState === 'AVAILABLE' ? 'success' :
                    packageState === 'RECALLED' || packageState === 'EXPIRED' || packageState === 'BLOCKED' ? 'danger' :
                    packageState === 'DISPATCHED' || packageState === 'RETURNED' ? 'warning' :
                    'neutral';
                return (
                <Card>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem', paddingBottom: '1rem', borderBottom: '1px solid var(--border-light)' }}>
                        <h3 style={{ margin: 0, fontSize: '1.25rem' }}>Package Details</h3>
                        <StatusBadge 
                            status={packageState} 
                            type={badgeType} 
                        />
                    </div>
                    
                    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: '1rem', marginBottom: '1.5rem' }}>
                        <div>
                            <span style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-tertiary)' }}>Package ID</span>
                            <strong style={{ fontSize: '1.1rem' }}>{result.packageId}</strong>
                        </div>
                        <div>
                            <span style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-tertiary)' }}>Current Owner</span>
                            <strong style={{ fontSize: '1.1rem' }}>{result.currentOwner}</strong>
                        </div>
                        {typeof result.recallStatus === 'boolean' && (
                            <div>
                                <span style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-tertiary)' }}>Recall Status</span>
                                <strong style={{ fontSize: '1.1rem', color: result.recallStatus ? 'var(--danger)' : 'var(--text-primary)' }}>
                                    {result.recallStatus ? 'RECALLED' : 'NOT_RECALLED'}
                                </strong>
                            </div>
                        )}
                    </div>

                    <div>
                        <span style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-tertiary)', marginBottom: '0.5rem' }}>Raw Record</span>
                        <pre style={{ margin: 0, fontSize: '0.85rem', background: 'var(--glass-bg-inner)', color: 'var(--text-primary)', padding: '1rem', borderRadius: '8px', overflowX: 'auto', border: '1px solid var(--border-light)' }}>
                            {JSON.stringify(result, null, 2)}
                        </pre>
                    </div>
                </Card>
                );
            })()}
        </div>
    );
};
