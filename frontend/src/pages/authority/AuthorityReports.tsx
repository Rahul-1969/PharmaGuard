import React, { useEffect, useState } from 'react';
import {
    authorityBlockPackage,
    authorityRecallPackage,
    getAuthorityReports,
    queryPackage,
    updateAuthorityReportNotes,
} from '../../api/client';
import type { ReportResponse } from '../../types/report';
import { Card } from '../../components/ui/Card';
import { Button } from '../../components/ui/Button';
import { Alert } from '../../components/ui/Alert';
import { StatusBadge } from '../../components/ui/StatusBadge';

const TERMINAL_STATES = new Set(['RECALLED', 'BLOCKED', 'EXPIRED']);
const ELIGIBLE_COMPLIANCE_STATES = new Set([
    'REGISTERED',
    'MANUFACTURED',
    'DISPATCHED',
    'RECEIVED',
    'AVAILABLE',
    'SOLD',
    'RETURNED',
]);

type PackageLookupState =
    | { status: 'loaded'; state: string }
    | { status: 'error'; message: string };

const fetchAuthorityData = async (): Promise<{
    reports: ReportResponse[];
    notes: Record<number, string>;
    states: Record<string, PackageLookupState>;
}> => {
    const data = await getAuthorityReports();
    const initialNotes: Record<number, string> = {};
    for (const report of data) {
        initialNotes[report.id] = report.reviewNotes || '';
    }

    const uniquePkgIds = Array.from(new Set(data.map((r) => r.packageId).filter(Boolean)));
    const stateEntries = await Promise.all(
        uniquePkgIds.map(async (pkgId): Promise<[string, PackageLookupState]> => {
            try {
                const pkg = await queryPackage(pkgId);
                const st = (pkg.currentState || pkg.state || '').trim();
                if (!st) {
                    return [pkgId, { status: 'error', message: 'Ledger state missing from query response.' }];
                }
                return [pkgId, { status: 'loaded', state: st }];
            } catch (err: any) {
                return [pkgId, { status: 'error', message: err?.message || 'Unable to verify package state on ledger.' }];
            }
        })
    );
    const nextStates: Record<string, PackageLookupState> = {};
    for (const [pkgId, lookup] of stateEntries) {
        nextStates[pkgId] = lookup;
    }
    return { reports: data, notes: initialNotes, states: nextStates };
};

export const AuthorityReports: React.FC = () => {
    const [reports, setReports] = useState<ReportResponse[]>([]);
    const [notesById, setNotesById] = useState<Record<number, string>>({});
    const [packageStates, setPackageStates] = useState<Record<string, PackageLookupState>>({});
    const [loading, setLoading] = useState(true);
    const [loadError, setLoadError] = useState<string | null>(null);
    const [actionMessage, setActionMessage] = useState<string | null>(null);
    const [actionError, setActionError] = useState<string | null>(null);
    const [pendingActionKey, setPendingActionKey] = useState<string | null>(null);

    const applyLoadedData = (loaded: {
        reports: ReportResponse[];
        notes: Record<number, string>;
        states: Record<string, PackageLookupState>;
    }) => {
        setReports(loaded.reports);
        setNotesById(loaded.notes);
        setPackageStates(loaded.states);
        setLoadError(null);
    };

    const loadEscalatedReports = async () => {
        try {
            setLoading(true);
            const loaded = await fetchAuthorityData();
            applyLoadedData(loaded);
        } catch (err: any) {
            setLoadError(err.message || 'Failed to load escalated reports.');
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        let active = true;
        fetchAuthorityData()
            .then((loaded) => {
                if (active) {
                    applyLoadedData(loaded);
                }
            })
            .catch((err: any) => {
                if (active) {
                    setLoadError(err.message || 'Failed to load escalated reports.');
                }
            })
            .finally(() => {
                if (active) {
                    setLoading(false);
                }
            });
        return () => {
            active = false;
        };
    }, []);

    const handleSaveNotes = async (id: number) => {
        if (pendingActionKey) return;
        try {
            setPendingActionKey(`notes-${id}`);
            setActionError(null);
            const notes = notesById[id] ?? '';
            await updateAuthorityReportNotes(id, notes);
            setActionMessage(`Review notes saved for report #${id}.`);
            await loadEscalatedReports();
        } catch (err: any) {
            setActionMessage(null);
            setActionError(err.message || 'Failed to save review notes');
        } finally {
            setPendingActionKey(null);
        }
    };

    const handleComplianceAction = async (packageId: string, action: 'recall' | 'block') => {
        if (pendingActionKey) return;
        const label = action === 'recall' ? 'RECALLED' : 'BLOCKED';
        if (!window.confirm(`Confirm marking package ${packageId} as ${label} on the ledger?`)) {
            return;
        }
        try {
            setPendingActionKey(`${action}-${packageId}`);
            setActionError(null);
            if (action === 'recall') {
                await authorityRecallPackage(packageId);
            } else {
                await authorityBlockPackage(packageId);
            }
            setActionMessage(`Package ${packageId} transitioned to ${label}.`);
            await loadEscalatedReports();
        } catch (err: any) {
            setActionMessage(null);
            setActionError(err.message || `Failed to transition ${packageId} to ${label}`);
        } finally {
            setPendingActionKey(null);
        }
    };

    if (loading) {
        return <div style={{ maxWidth: '900px', margin: '0 auto', color: 'var(--text-secondary)' }}>Loading escalated reports...</div>;
    }

    return (
        <div style={{ maxWidth: '900px', margin: '0 auto' }}>
            <div style={{ marginBottom: '2rem' }}>
                <h1 style={{ fontSize: '2rem', marginBottom: '0.5rem' }}>Authority Reports</h1>
                <p style={{ color: 'var(--text-secondary)', marginBottom: 0 }}>
                    Review reports escalated for regulatory oversight and issue package recalls or blocks when warranted.
                </p>
            </div>

            {loadError && (
                <div style={{ marginBottom: '1.25rem' }}>
                    <Alert type="error" message={loadError} />
                </div>
            )}
            {actionMessage && (
                <div style={{ marginBottom: '1.25rem' }}>
                    <Alert type="success" message={actionMessage} />
                </div>
            )}
            {actionError && (
                <div style={{ marginBottom: '1.25rem' }}>
                    <Alert type="error" message={actionError} />
                </div>
            )}

            <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                {reports.map((report) => {
                    const lookup = packageStates[report.packageId];
                    const pkgState = lookup?.status === 'loaded' ? lookup.state : null;
                    const isTerminal = pkgState ? TERMINAL_STATES.has(pkgState) : false;
                    const canShowComplianceActions =
                        lookup?.status === 'loaded' && ELIGIBLE_COMPLIANCE_STATES.has(lookup.state);

                    return (
                        <Card key={report.id}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1rem', flexWrap: 'wrap', gap: '0.5rem' }}>
                                <strong style={{ fontSize: '1.1rem' }}>Report #{report.id}: {report.packageId}</strong>
                                <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
                                    <StatusBadge status={report.status} type="warning" />
                                    {pkgState && (
                                        <StatusBadge
                                            status={`Package: ${pkgState}`}
                                            type={isTerminal ? 'danger' : 'neutral'}
                                        />
                                    )}
                                    {lookup?.status === 'error' && (
                                        <StatusBadge status="Package: Lookup Failed" type="danger" />
                                    )}
                                </div>
                            </div>

                            {lookup?.status === 'error' && (
                                <div style={{ marginBottom: '1rem' }}>
                                    <Alert
                                        type="warning"
                                        message={`Unable to verify package ledger state (${lookup.message}). Compliance actions are hidden until package lookup succeeds.`}
                                    />
                                </div>
                            )}

                            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '0.75rem', marginBottom: '1rem', fontSize: '0.92rem' }}>
                                <div><span style={{ color: 'var(--text-tertiary)' }}>Reason:</span> {report.reason}</div>
                                <div><span style={{ color: 'var(--text-tertiary)' }}>Submitted:</span> {new Date(report.createdAt).toLocaleString()}</div>
                            </div>

                            <div style={{ marginBottom: '1.25rem', fontSize: '0.95rem' }}>
                                <span style={{ color: 'var(--text-tertiary)' }}>Description:</span>{' '}
                                <span style={{ color: 'var(--text-primary)' }}>{report.description || 'No description provided.'}</span>
                            </div>

                            <div>
                                <label htmlFor={`notes-${report.id}`} style={{ display: 'block', fontWeight: 600, marginBottom: '0.5rem', color: 'var(--text-primary)' }}>
                                    Review Notes
                                </label>
                                <textarea
                                    id={`notes-${report.id}`}
                                    rows={3}
                                    value={notesById[report.id] ?? ''}
                                    onChange={(e) => setNotesById((prev) => ({ ...prev, [report.id]: e.target.value }))}
                                    style={{
                                        width: '100%',
                                        padding: '0.75rem',
                                        borderRadius: '8px',
                                        border: '1px solid var(--border-light)',
                                        background: 'var(--glass-bg-inner)',
                                        color: 'var(--text-primary)',
                                        fontFamily: 'inherit',
                                        boxSizing: 'border-box',
                                    }}
                                />
                                <div style={{ display: 'flex', gap: '0.75rem', marginTop: '0.75rem', flexWrap: 'wrap', alignItems: 'center' }}>
                                    <Button
                                        type="button"
                                        style={{ width: 'auto' }}
                                        isLoading={pendingActionKey === `notes-${report.id}`}
                                        disabled={pendingActionKey !== null}
                                        onClick={() => void handleSaveNotes(report.id)}
                                    >
                                        Save Notes
                                    </Button>
                                    {canShowComplianceActions && (
                                        <>
                                            <Button
                                                type="button"
                                                variant="danger"
                                                style={{ width: 'auto' }}
                                                isLoading={pendingActionKey === `recall-${report.packageId}`}
                                                disabled={pendingActionKey !== null}
                                                onClick={() => void handleComplianceAction(report.packageId, 'recall')}
                                            >
                                                Recall Package
                                            </Button>
                                            <Button
                                                type="button"
                                                variant="secondary"
                                                style={{ width: 'auto' }}
                                                isLoading={pendingActionKey === `block-${report.packageId}`}
                                                disabled={pendingActionKey !== null}
                                                onClick={() => void handleComplianceAction(report.packageId, 'block')}
                                            >
                                                Block Package
                                            </Button>
                                        </>
                                    )}
                                </div>
                            </div>
                        </Card>
                    );
                })}
                {!loadError && reports.length === 0 && (
                    <Card>
                        <p style={{ margin: 0, color: 'var(--text-secondary)', textAlign: 'center' }}>No escalated reports found.</p>
                    </Card>
                )}
            </div>
        </div>
    );
};