import React, { useEffect, useState } from 'react';
import {
    authorityBlockPackage,
    authorityRecallPackage,
    getAuthorityReports,
    updateAuthorityReportNotes,
} from '../../api/client';

export const AuthorityReports: React.FC = () => {
    const [reports, setReports] = useState<any[]>([]);
    const [loading, setLoading] = useState(true);
    const [actionMessage, setActionMessage] = useState<string | null>(null);
    const [actionError, setActionError] = useState<string | null>(null);

    const fetchReports = () => {
        getAuthorityReports()
            .then(setReports)
            .catch(console.error)
            .finally(() => setLoading(false));
    };

    useEffect(() => {
        fetchReports();
    }, []);

    const handleSaveNotes = async (id: number, notes: string) => {
        try {
            setActionError(null);
            await updateAuthorityReportNotes(id, notes);
            setActionMessage(`Review notes saved for report #${id}.`);
            fetchReports();
        } catch (err: any) {
            setActionMessage(null);
            setActionError(err.message);
        }
    };

    const handleComplianceAction = async (packageId: string, action: 'recall' | 'block') => {
        const label = action === 'recall' ? 'RECALLED' : 'BLOCKED';
        if (!window.confirm(`Confirm marking package ${packageId} as ${label} on the ledger?`)) {
            return;
        }
        try {
            setActionError(null);
            if (action === 'recall') {
                await authorityRecallPackage(packageId);
            } else {
                await authorityBlockPackage(packageId);
            }
            setActionMessage(`Package ${packageId} transitioned to ${label}.`);
            fetchReports();
        } catch (err: any) {
            setActionMessage(null);
            setActionError(err.message || `Failed to transition ${packageId} to ${label}`);
        }
    };

    if (loading) return <div className="p-6">Loading...</div>;

    return (
        <div className="p-6">
            <h1 className="text-2xl font-bold mb-4">Authority Reports</h1>
            {actionMessage && (
                <div style={{ marginBottom: '1rem', padding: '0.75rem', borderRadius: '6px', background: '#dcfce7', color: '#166534' }}>
                    {actionMessage}
                </div>
            )}
            {actionError && (
                <div style={{ marginBottom: '1rem', padding: '0.75rem', borderRadius: '6px', background: '#fee2e2', color: '#991b1b' }}>
                    {actionError}
                </div>
            )}
            
            <div className="space-y-6">
                {reports.map(report => (
                    <div key={report.id} className="bg-white p-6 rounded shadow border">
                        <div className="grid grid-cols-2 gap-4 mb-4">
                            <div><strong>Report ID:</strong> {report.id}</div>
                            <div><strong>Package ID:</strong> {report.packageId}</div>
                            <div><strong>Reason:</strong> {report.reason}</div>
                            <div><strong>Status:</strong> {report.status}</div>
                            <div className="col-span-2"><strong>Description:</strong> {report.description}</div>
                        </div>
                        
                        <div>
                            <label className="block font-bold mb-2">Review Notes:</label>
                            <textarea
                                className="w-full border p-2 rounded"
                                rows={3}
                                defaultValue={report.reviewNotes || ''}
                                id={`notes-${report.id}`}
                            ></textarea>
                            <div style={{ display: 'flex', gap: '0.5rem', marginTop: '0.5rem', flexWrap: 'wrap' }}>
                                <button 
                                    onClick={() => {
                                        const notes = (document.getElementById(`notes-${report.id}`) as HTMLTextAreaElement).value;
                                        handleSaveNotes(report.id, notes);
                                    }}
                                    className="bg-blue-600 text-white px-4 py-2 rounded hover:bg-blue-700"
                                >
                                    Save Notes
                                </button>
                                <button
                                    type="button"
                                    onClick={() => void handleComplianceAction(report.packageId, 'recall')}
                                    className="bg-red-600 text-white px-4 py-2 rounded hover:bg-red-700"
                                >
                                    Recall Package
                                </button>
                                <button
                                    type="button"
                                    onClick={() => void handleComplianceAction(report.packageId, 'block')}
                                    className="bg-gray-800 text-white px-4 py-2 rounded hover:bg-gray-900"
                                >
                                    Block Package
                                </button>
                            </div>
                        </div>
                    </div>
                ))}
                {reports.length === 0 && <p>No escalated reports found.</p>}
            </div>
        </div>
    );
};