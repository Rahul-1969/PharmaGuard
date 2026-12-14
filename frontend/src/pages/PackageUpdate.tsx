import React, { useState } from 'react';
import { queryPackage, updatePackageState } from '../api/client';
import { useAuth } from '../hooks/useAuth';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';
import { Select } from '../components/ui/Select';
import { StatusBadge } from '../components/ui/StatusBadge';

const ROLE_ALLOWED_STATES: Record<string, string[]> = {
    MANUFACTURER: ['MANUFACTURED', 'DISPATCHED', 'AVAILABLE', 'RECALLED', 'EXPIRED'],
    DISTRIBUTOR: ['DISPATCHED', 'RECEIVED'],
    WHOLESALER: ['DISPATCHED', 'RECEIVED'],
    PHARMACY: ['RECEIVED', 'AVAILABLE', 'SOLD', 'RETURNED'],
    ADMIN: ['RECALLED', 'EXPIRED', 'BLOCKED']
};

const VALID_NEXT_BY_STATE: Record<string, string[]> = {
    REGISTERED: ['MANUFACTURED'],
    MANUFACTURED: ['DISPATCHED'],
    DISPATCHED: ['RECEIVED'],
    RECEIVED: ['AVAILABLE'],
    AVAILABLE: ['SOLD'],
    SOLD: ['RETURNED'],
    RETURNED: ['AVAILABLE'],
    RECALLED: [],
    EXPIRED: [],
    BLOCKED: []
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

const TERMINAL_STATES = new Set(['RECALLED', 'EXPIRED', 'BLOCKED']);

export const PackageUpdate: React.FC = () => {
    const { user } = useAuth();
    const roleAllowedStates = ROLE_ALLOWED_STATES[user?.role || ''] || [];
    const [inspectedState, setInspectedState] = useState<string | null>(null);
    const [checkingState, setCheckingState] = useState(false);

    const stateOptions = ALL_STATE_OPTIONS.filter(opt => {
        if (!roleAllowedStates.includes(opt.value)) return false;
        if (!inspectedState) return true;
        if (TERMINAL_STATES.has(inspectedState)) return false;
        if (TERMINAL_STATES.has(opt.value)) return true;
        return (VALID_NEXT_BY_STATE[inspectedState] || []).includes(opt.value);
    });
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
        if (e.target.name === 'packageId') {
            setInspectedState(null);
        }
        setFormData({ ...formData, [e.target.name]: e.target.value });
    };

    const handleCheckCurrentState = async () => {
        if (!formData.packageId.trim()) return;
        setError(null);
        setCheckingState(true);
        try {
            const pkg = await queryPackage(formData.packageId.trim());
            const current = pkg.currentState || pkg.state || null;
            setInspectedState(current);
        } catch (err: any) {
            setInspectedState(null);
            setError(err.message);
        } finally {
            setCheckingState(false);
        }
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!hasAllowedStates || !activeState) {
            setError('No state transitions are permitted for your role on this package.');
            return;
        }
        setError(null);
        setResult(null);
        setLoading(true);
        try {
            const res = await updatePackageState(formData.packageId, activeState);
            setResult(res);
            setInspectedState(activeState);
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
                {roleAllowedStates.length === 0 ? (
                    <Alert type="error" message="No package state transitions are available for your account role." />
                ) : (
                    <form onSubmit={handleSubmit}>
                        <div style={{ display: 'flex', gap: '0.75rem', alignItems: 'flex-end' }}>
                            <div style={{ flex: 1 }}>
                                <Input label="Package ID" type="text" name="packageId" value={formData.packageId} onChange={handleChange} required placeholder="e.g. PKG-001" />
                            </div>
                            <div style={{ marginBottom: '1.25rem' }}>
                                <Button type="button" variant="secondary" isLoading={checkingState} disabled={!formData.packageId.trim()} onClick={() => void handleCheckCurrentState()} style={{ width: 'auto' }}>
                                    Check State
                                </Button>
                            </div>
                        </div>

                        {inspectedState && (
                            <div style={{ marginBottom: '1rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                                <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>Current ledger state:</span>
                                <StatusBadge status={inspectedState} type={TERMINAL_STATES.has(inspectedState) ? 'danger' : 'neutral'} />
                            </div>
                        )}

                        {hasAllowedStates ? (
                            <>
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
                            </>
                        ) : (
                            <Alert type="warning" message={`No valid next state is permitted for your role from state "${inspectedState}".`} />
                        )}
                    </form>
                )}
            </Card>

            <div style={{ marginTop: '2rem' }}>
                {error && <Alert type="error" message={error} />}

                {result && (
                    <Card style={{ background: 'var(--success-bg)', borderColor: 'var(--success)' }}>
                        <h3 style={{ margin: '0 0 0.5rem 0', color: 'var(--success)' }}>State Updated</h3>
                        <pre style={{ margin: 0, fontSize: '0.85rem', background: 'var(--glass-bg-inner)', color: 'var(--text-primary)', border: '1px solid var(--border-light)', padding: '1rem', borderRadius: '8px', overflowX: 'auto' }}>
                            {JSON.stringify(result, null, 2)}
                        </pre>
                    </Card>
                )}
            </div>
        </div>
    );
};
