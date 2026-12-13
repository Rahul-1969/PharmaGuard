import React, { useState } from 'react';
import { updatePackageState } from '../api/client';
import { useAuth } from '../hooks/useAuth';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';
import { Select } from '../components/ui/Select';

const ROLE_ALLOWED_STATES: Record<string, string[]> = {
    MANUFACTURER: ['MANUFACTURED', 'DISPATCHED', 'AVAILABLE', 'RECALLED', 'EXPIRED'],
    DISTRIBUTOR: ['DISPATCHED', 'RECEIVED'],
    WHOLESALER: ['DISPATCHED', 'RECEIVED'],
    PHARMACY: ['RECEIVED', 'AVAILABLE', 'SOLD', 'RETURNED'],
    ADMIN: ['RECALLED', 'EXPIRED', 'BLOCKED']
};

const ALL_STATE_OPTIONS = [
    { value: 'MANUFACTURED', label: 'Manufactured' },
    { value: 'DISPATCHED', label: 'Dispatched' },
    { value: 'RECEIVED', label: 'Received' },
    { value: 'AVAILABLE', label: 'Available (For Sale)' },
    { value: 'SOLD', label: 'Sold' },
    { value: 'RETURNED', label: 'Returned' },
    { value: 'RECALLED', label: 'Recalled' },
    { value: 'EXPIRED', label: 'Expired' },
    { value: 'BLOCKED', label: 'Blocked' }
];

export const PackageUpdate: React.FC = () => {
    const { user } = useAuth();
    const allowedStates = ROLE_ALLOWED_STATES[user?.role || ''] || [];
    const stateOptions = ALL_STATE_OPTIONS.filter(opt => allowedStates.includes(opt.value));
    const hasAllowedStates = stateOptions.length > 0;

    const [formData, setFormData] = useState({
        packageId: '',
        newState: stateOptions[0]?.value || ''
    });
    const [result, setResult] = useState<any>(null);
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);

    const activeState = stateOptions.some(opt => opt.value === formData.newState)
        ? formData.newState
        : (stateOptions[0]?.value || '');

    const handleChange = (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => {
        setFormData({ ...formData, [e.target.name]: e.target.value });
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!hasAllowedStates || !activeState) {
            setError('No state transitions are permitted for your role.');
            return;
        }
        setError(null);
        setResult(null);
        setLoading(true);
        try {
            const res = await updatePackageState(formData.packageId, activeState);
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
                <h1 style={{ fontSize: '2rem', marginBottom: '0.5rem' }}>Update Package State</h1>
                <p style={{ color: 'var(--text-secondary)' }}>Update the condition or lifecycle status of a package.</p>
            </div>

            <Card>
                {!hasAllowedStates ? (
                    <Alert type="error" message="No package state transitions are available for your account role." />
                ) : (
                    <form onSubmit={handleSubmit}>
                        <Input label="Package ID" type="text" name="packageId" value={formData.packageId} onChange={handleChange} required placeholder="e.g. PKG-001" />

                        <Select
                            label="New State"
                            name="newState"
                            value={activeState}
                            onChange={handleChange}
                            required
                            options={stateOptions}
                        />

                        <div style={{ marginTop: '1.5rem' }}>
                            <Button type="submit" isLoading={loading} disabled={!hasAllowedStates}>
                                {loading ? 'Updating State...' : 'Update State'}
                            </Button>
                        </div>
                    </form>
                )}
            </Card>

            <div style={{ marginTop: '2rem' }}>
                {error && <Alert type="error" message={error} />}

                {result && (
                    <Card style={{ background: 'var(--success-bg)', borderColor: 'var(--success)' }}>
                        <h3 style={{ margin: '0 0 0.5rem 0', color: 'var(--success)' }}>State Updated</h3>
                        <pre style={{ margin: 0, fontSize: '0.85rem', background: 'rgba(255,255,255,0.5)', padding: '1rem', borderRadius: '8px', overflowX: 'auto' }}>
                            {JSON.stringify(result, null, 2)}
                        </pre>
                    </Card>
                )}
            </div>
        </div>
    );
};
