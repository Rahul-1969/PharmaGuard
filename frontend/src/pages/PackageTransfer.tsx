import React, { useState } from 'react';
import { transferPackage } from '../api/client';
import type { TransferPackageRequest } from '../types/package';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';

export const PackageTransfer: React.FC = () => {
    const [formData, setFormData] = useState<TransferPackageRequest>({
        packageId: '',
        currentOwner: '',
        newOwner: ''
    });
    const [result, setResult] = useState<any>(null);
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);

    const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        setFormData({ ...formData, [e.target.name]: e.target.value });
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        setError(null);
        setResult(null);
        setLoading(true);
        try {
            const res = await transferPackage(formData.packageId, formData);
            setResult(res);
        } catch (err: any) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    };

    return (
        <div style={{ maxWidth: '600px', margin: '0 auto' }}>
            <div style={{ marginBottom: '2rem' }}>
                <h1 style={{ fontSize: '2rem', marginBottom: '0.5rem' }}>Transfer Package</h1>
                <p style={{ color: 'var(--text-secondary)' }}>Transfer ownership of a package to the next supply chain entity.</p>
            </div>

            <Card>
                <form onSubmit={handleSubmit}>
                    <Input label="Package ID" type="text" name="packageId" value={formData.packageId} onChange={handleChange} required placeholder="e.g. PKG-001" />
                    <Input label="Current Owner" type="text" name="currentOwner" value={formData.currentOwner} onChange={handleChange} required placeholder="e.g. PharmaCorp" />
                    <Input label="New Owner" type="text" name="newOwner" value={formData.newOwner} onChange={handleChange} required placeholder="e.g. DistributorCorp" />

                    <div style={{ marginTop: '1.5rem' }}>
                        <Button type="submit" isLoading={loading}>
                            {loading ? 'Transferring...' : 'Transfer Package'}
                        </Button>
                    </div>
                </form>
            </Card>

            <div style={{ marginTop: '2rem' }}>
                {error && <Alert type="error" message={error} />}
                
                {result && (
                    <Card style={{ background: 'var(--success-bg)', borderColor: 'var(--success)' }}>
                        <h3 style={{ margin: '0 0 0.5rem 0', color: 'var(--success)' }}>Transfer Successful</h3>
                        <pre style={{ margin: 0, fontSize: '0.85rem', background: 'var(--glass-bg-inner)', color: 'var(--text-primary)', border: '1px solid var(--border-light)', padding: '1rem', borderRadius: '8px', overflowX: 'auto' }}>
                            {JSON.stringify(result, null, 2)}
                        </pre>
                    </Card>
                )}
            </div>
        </div>
    );
};
