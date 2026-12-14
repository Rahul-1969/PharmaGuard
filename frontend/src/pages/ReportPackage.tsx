import React, { useState, useEffect, useRef } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { submitReport } from '../api/client';
import type { ReportReason, ReportResponse } from '../types/report';
import { REPORT_REASON_LABELS } from '../types/report';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';
import { Select } from '../components/ui/Select';
import { Icon } from '../components/ui/Icon';

const REASONS = Object.keys(REPORT_REASON_LABELS) as ReportReason[];

type SubmitState = 'idle' | 'submitting' | 'success' | 'rate-limited' | 'error';

export const ReportPackage: React.FC = () => {
    const location = useLocation();
    const navigate = useNavigate();
    const fileInputRef = useRef<HTMLInputElement>(null);

    const [packageId, setPackageId] = useState('');
    const [reason, setReason] = useState<ReportReason>('OTHER');
    const [description, setDescription] = useState('');
    const [reporterContact, setReporterContact] = useState('');
    const [photo, setPhoto] = useState<File | null>(null);

    const [submitState, setSubmitState] = useState<SubmitState>('idle');
    const [successData, setSuccessData] = useState<ReportResponse | null>(null);
    const [errorMsg, setErrorMsg] = useState('');

    useEffect(() => {
        const params = new URLSearchParams(location.search);
        const pkgId = params.get('packageId');
        if (pkgId) setPackageId(pkgId);

        // Pre-select reason from query param if provided
        const preReason = params.get('reason') as ReportReason | null;
        if (preReason && REASONS.includes(preReason)) setReason(preReason);
    }, [location.search]);

    const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        const file = e.target.files?.[0] ?? null;
        setPhoto(file);
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!packageId.trim()) return;

        setSubmitState('submitting');
        setErrorMsg('');

        try {
            const formData = new FormData();
            formData.append('packageId', packageId.trim());
            formData.append('reason', reason);
            if (description.trim()) formData.append('description', description.trim());
            if (reporterContact.trim()) formData.append('reporterContact', reporterContact.trim());
            if (photo) formData.append('photo', photo);

            const result = await submitReport(formData);
            setSuccessData(result);
            setSubmitState('success');
        } catch (err: any) {
            const msg: string = err.message || 'Submission failed.';
            if (err.status === 429 || msg.toLowerCase().includes('rate limit')) {
                setSubmitState('rate-limited');
                setErrorMsg(msg);
            } else {
                setSubmitState('error');
                setErrorMsg(msg);
            }
        }
    };

    const reasonOptions = REASONS.map(r => ({
        value: r,
        label: REPORT_REASON_LABELS[r]
    }));

    if (submitState === 'success' && successData) {
        return (
            <div style={{ maxWidth: '600px', margin: '0 auto', padding: '2rem 0' }}>
                <Card style={{ background: 'var(--success-bg)', borderColor: 'var(--success)', textAlign: 'center', padding: '3rem 2rem' }}>
                    <div style={{ marginBottom: '1rem', color: 'var(--success)' }}><Icon name="success" size={48} /></div>
                    <h2 style={{ color: 'var(--success)', marginBottom: '1rem', fontSize: '1.75rem' }}>
                        Report Submitted
                    </h2>
                    <p style={{ color: 'var(--text-secondary)', marginBottom: '1.5rem', fontSize: '1.1rem' }}>
                        Thank you. Your report has been recorded and will be reviewed by our team.
                    </p>
                    
                    <div style={{
                        background: 'var(--bg-primary)', 
                        borderRadius: '12px', 
                        padding: '1.5rem',
                        display: 'inline-block', 
                        textAlign: 'left' as const, 
                        minWidth: '280px',
                        border: '1px solid var(--border-light)'
                    }}>
                        <div style={{ color: 'var(--text-tertiary)', fontSize: '0.85rem', marginBottom: '0.3rem', textTransform: 'uppercase', fontWeight: 600 }}>
                            Report Reference
                        </div>
                        <div style={{ fontFamily: 'monospace', fontSize: '1.25rem', color: 'var(--text-primary)', fontWeight: 700 }}>
                            #{successData.id}
                        </div>
                        
                        <div style={{ borderTop: '1px solid var(--border-light)', margin: '1rem 0' }}></div>
                        
                        <div style={{ fontSize: '0.9rem', color: 'var(--text-secondary)' }}>
                            <div style={{ marginBottom: '0.5rem' }}>Package: <strong style={{ color: 'var(--text-primary)' }}>{successData.packageId}</strong></div>
                            <div>Status: <strong style={{ color: 'var(--success)' }}>{successData.status}</strong></div>
                            {successData.hasPhoto && (
                                <div style={{ marginTop: '0.5rem', color: 'var(--primary)', fontWeight: 500, display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                                    <Icon name="camera" size={16} /> Photo attached
                                </div>
                            )}
                        </div>
                    </div>
                    
                    <p style={{ color: 'var(--text-tertiary)', fontSize: '0.85rem', marginTop: '2rem' }}>
                        This report is anonymous. Keep your reference number <strong>#{successData.id}</strong> for your records.
                    </p>

                    <div style={{ marginTop: '2rem' }}>
                        <Button onClick={() => navigate('/')} style={{ width: 'auto' }}>
                            Return to Home
                        </Button>
                    </div>
                </Card>
            </div>
        );
    }

    return (
        <div style={{ maxWidth: '600px', margin: '0 auto', padding: '2rem 0' }}>
            <div style={{ marginBottom: '2rem' }}>
                <div style={{ 
                    display: 'inline-block',
                    padding: '0.3rem 0.8rem',
                    background: 'var(--warning-bg)',
                    border: '1px solid var(--warning)',
                    borderRadius: '20px',
                    fontSize: '0.75rem',
                    fontWeight: 600,
                    color: 'var(--warning)',
                    letterSpacing: '0.08em',
                    textTransform: 'uppercase',
                    marginBottom: '1rem'
                }}>
                    ⚠ Consumer Report
                </div>
                <h1 style={{ fontSize: '2rem', marginBottom: '0.5rem', color: 'var(--text-primary)' }}>Report a Suspicious Package</h1>
                <p style={{ color: 'var(--text-secondary)' }}>
                    Reports are anonymous and reviewed by our compliance team.
                    Only report packages you have personally observed to be suspicious.
                </p>
            </div>

            {submitState === 'rate-limited' && (
                <div style={{ marginBottom: '1.5rem' }}>
                    <Alert type="warning" message="Submission Limit Reached. A report for this package was already submitted from your location recently. Please wait at least 10 minutes before submitting another report for the same package." />
                </div>
            )}

            {submitState === 'error' && (
                <div style={{ marginBottom: '1.5rem' }}>
                    <Alert type="error" message={errorMsg || "Submission Failed"} />
                </div>
            )}

            <Card>
                <form onSubmit={handleSubmit}>
                    <fieldset style={{ border: 'none', margin: 0, padding: 0 }} disabled={submitState === 'submitting'}>

                        <Input
                            label="Package ID"
                            type="text"
                            required
                            value={packageId}
                            onChange={e => setPackageId(e.target.value)}
                            placeholder="e.g. PKG-001"
                        />

                        <Select
                            label="Reason for Report"
                            required
                            value={reason}
                            onChange={e => setReason(e.target.value as ReportReason)}
                            options={reasonOptions}
                        />

                        <div style={{ marginBottom: '1.5rem' }}>
                            <label style={{ display: 'block', fontSize: '0.9rem', fontWeight: 600, marginBottom: '0.5rem', color: 'var(--text-primary)' }}>
                                Description <span style={{ fontWeight: 400, color: 'var(--text-tertiary)', fontSize: '0.8rem', marginLeft: '0.4rem' }}>(optional, max 2000 chars)</span>
                            </label>
                            <textarea
                                value={description}
                                onChange={e => setDescription(e.target.value)}
                                maxLength={2000}
                                placeholder="Describe what made this package suspicious..."
                                style={{
                                    width: '100%',
                                    padding: '0.75rem 1rem',
                                    borderRadius: '8px',
                                    border: '1px solid var(--border-light)',
                                    background: 'var(--bg-primary)',
                                    color: 'var(--text-primary)',
                                    fontSize: '0.95rem',
                                    minHeight: '100px',
                                    resize: 'vertical',
                                    boxSizing: 'border-box',
                                    fontFamily: 'inherit'
                                }}
                            />
                        </div>

                        <Input
                            label="Your Contact (optional, for follow-up only)"
                            type="text"
                            value={reporterContact}
                            onChange={e => setReporterContact(e.target.value)}
                            placeholder="Email or phone (optional)"
                        />

                        {/* Photo Upload */}
                        <div style={{ marginBottom: '1.5rem' }}>
                            <label style={{ display: 'block', fontSize: '0.9rem', fontWeight: 600, marginBottom: '0.5rem', color: 'var(--text-primary)' }}>
                                Photo Evidence
                                <span style={{ fontWeight: 400, color: 'var(--text-tertiary)', fontSize: '0.8rem', marginLeft: '0.4rem' }}>(optional, JPEG or PNG, max 5 MB)</span>
                            </label>
                            <div
                                style={{
                                    width: '100%',
                                    padding: '1.5rem',
                                    background: photo ? 'var(--primary-bg)' : 'var(--bg-tertiary)',
                                    border: `2px dashed ${photo ? 'var(--primary)' : 'var(--border-light)'}`,
                                    borderRadius: '8px',
                                    textAlign: 'center',
                                    cursor: 'pointer',
                                    boxSizing: 'border-box',
                                    transition: 'border-color 0.2s, background 0.2s',
                                }}
                                onClick={() => fileInputRef.current?.click()}
                            >
                                <input
                                    ref={fileInputRef}
                                    type="file"
                                    accept="image/jpeg,image/png"
                                    style={{ display: 'none' }}
                                    onChange={handleFileChange}
                                />
                                {photo ? (
                                    <div>
                                        <div style={{ marginBottom: '0.4rem', color: 'var(--text-secondary)' }}><Icon name="camera" size={24} /></div>
                                        <div style={{ color: 'var(--primary)', fontWeight: 600 }}>{photo.name}</div>
                                        <div style={{ color: 'var(--text-tertiary)', fontSize: '0.8rem', marginTop: '0.2rem' }}>
                                            {(photo.size / 1024 / 1024).toFixed(2)} MB (Click to change)
                                        </div>
                                    </div>
                                ) : (
                                    <div>
                                        <div style={{ marginBottom: '0.4rem', opacity: 0.5, color: 'var(--text-secondary)' }}><Icon name="link" size={32} /></div>
                                        <div style={{ color: 'var(--text-secondary)' }}>Click to attach a photo</div>
                                        <div style={{ color: 'var(--text-tertiary)', fontSize: '0.8rem', marginTop: '0.2rem' }}>
                                            JPEG or PNG only · Max 5 MB
                                        </div>
                                    </div>
                                )}
                            </div>
                        </div>

                        <div style={{ borderTop: '1px solid var(--border-light)', margin: '1.5rem 0' }}></div>

                        <p style={{ color: 'var(--text-tertiary)', fontSize: '0.8rem', margin: '0 0 1.5rem 0', display: 'flex', gap: '0.5rem' }}>
                            <Icon name="lock" size={14} style={{ marginTop: '0.1rem' }} />
                            <span>This report is anonymous. No personal data is required.<br/>Your IP address is hashed and used only for spam prevention.</span>
                        </p>

                        <Button
                            type="submit"
                            variant="danger"
                            isLoading={submitState === 'submitting'}
                            disabled={!packageId.trim()}
                        >
                            {submitState === 'submitting' ? 'Submitting…' : 'Submit Report'}
                        </Button>
                    </fieldset>
                </form>
            </Card>
        </div>
    );
};

export default ReportPackage;

