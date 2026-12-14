import React, { useEffect, useState } from 'react';
import { createPackage, getManufacturerOrganization } from '../api/client';
import type { CreatePackageRequest } from '../types/package';
import QRCodeDisplay from '../components/QRCodeDisplay';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';

export const PackageCreate: React.FC = () => {
    const [formData, setFormData] = useState<CreatePackageRequest>({
        packageId: '',
        productId: '',
        batchId: '',
        manufacturer: '',
        manufacturingDate: '',
        expiryDate: ''
    });
    const [result, setResult] = useState<any>(null);
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);

    useEffect(() => {
        let active = true;
        getManufacturerOrganization()
            .then(data => {
                if (active) {
                    setFormData(prev => ({ ...prev, manufacturer: data.orgName || '' }));
                }
            })
            .catch((err: any) => {
                if (active) {
                    setError(err.message || 'Unable to load approved manufacturer organization.');
                }
            });
        return () => {
            active = false;
        };
    }, []);

    const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        setFormData({ ...formData, [e.target.name]: e.target.value });
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!formData.manufacturer) {
            setError('Approved manufacturer organization must be loaded before creating a package.');
            return;
        }
        setError(null);
        setResult(null);
        setLoading(true);
        try {
            const res = await createPackage(formData);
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
                <h1 style={{ fontSize: '2rem', marginBottom: '0.5rem' }}>Create Package</h1>
                <p style={{ color: 'var(--text-secondary)' }}>Register a new pharmaceutical package on the blockchain.</p>
            </div>

            <Card>
                <form onSubmit={handleSubmit}>
                    <Input label="Package ID" type="text" name="packageId" value={formData.packageId} onChange={handleChange} required placeholder="e.g. PKG-001" />
                    <Input label="Product ID" type="text" name="productId" value={formData.productId} onChange={handleChange} required placeholder="e.g. PRD-XYZ" />
                    <Input label="Batch ID" type="text" name="batchId" value={formData.batchId} onChange={handleChange} required placeholder="e.g. BAT-2023" />
                    <Input
                        label="Manufacturer"
                        type="text"
                        name="manufacturer"
                        value={formData.manufacturer}
                        readOnly
                        required
                        placeholder="Loading organization..."
                    />
                    <Input label="Manufacturing Date" type="date" name="manufacturingDate" value={formData.manufacturingDate} onChange={handleChange} required />
                    <Input label="Expiry Date" type="date" name="expiryDate" value={formData.expiryDate} onChange={handleChange} required />

                    <div style={{ marginTop: '1.5rem' }}>
                        <Button type="submit" isLoading={loading} disabled={!formData.manufacturer}>
                            {loading ? 'Creating Package...' : 'Create Package'}
                        </Button>
                    </div>
                </form>
            </Card>

            <div style={{ marginTop: '2rem' }}>
                {error && <Alert type="error" message={error} />}

                {result && (
                    <Card style={{ background: 'var(--success-bg)', borderColor: 'var(--success)' }}>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                            <div>
                                <h3 style={{ margin: '0 0 0.5rem 0', color: 'var(--success)' }}>Successfully Created</h3>
                                <pre style={{ margin: 0, fontSize: '0.85rem', background: 'var(--glass-bg-inner)', color: 'var(--text-primary)', border: '1px solid var(--border-light)', padding: '1rem', borderRadius: '8px', overflowX: 'auto' }}>
                                    {JSON.stringify(result, null, 2)}
                                </pre>
                            </div>
                            <QRCodeDisplay packageId={formData.packageId} />
                        </div>
                    </Card>
                )}
            </div>
        </div>
    );
};
