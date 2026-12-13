import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { requestConsumerOtp, verifyConsumerOtp } from '../api/client';
import { getDefaultRouteForRole, useAuth } from '../hooks/useAuth';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';

export const ConsumerLogin: React.FC = () => {
    const [email, setEmail] = useState('');
    const [otp, setOtp] = useState('');
    const [step, setStep] = useState<1 | 2>(1);
    const [error, setError] = useState<string | null>(null);
    const [warning, setWarning] = useState<string | null>(null);
    const [success, setSuccess] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);
    const navigate = useNavigate();
    const { user, setSession, logout } = useAuth();

    const clearAlerts = () => {
        setError(null);
        setWarning(null);
        setSuccess(null);
    };

    const handleRequestOtp = async (e: React.FormEvent) => {
        e.preventDefault();
        clearAlerts();
        const trimmedEmail = email.trim();
        if (!trimmedEmail) {
            setError('Email address is required.');
            return;
        }
        setLoading(true);
        try {
            const res = await requestConsumerOtp(trimmedEmail);
            setOtp('');
            setStep(2);
            setSuccess(res.message || 'Verification code sent if the email address is valid.');
        } catch (err: any) {
            if (err.status === 429) {
                setWarning(err.message || 'Too many OTP requests. Please try again later.');
            } else {
                setError(err.message || 'Failed to request OTP');
            }
        } finally {
            setLoading(false);
        }
    };

    const handleResendOtp = async () => {
        clearAlerts();
        setLoading(true);
        try {
            const res = await requestConsumerOtp(email.trim());
            setOtp('');
            setSuccess(res.message || 'A new verification code has been requested.');
        } catch (err: any) {
            if (err.status === 429) {
                setWarning(err.message || 'Too many OTP requests. Please try again later.');
            } else {
                setError(err.message || 'Failed to resend OTP');
            }
        } finally {
            setLoading(false);
        }
    };

    const handleVerifyOtp = async (e: React.FormEvent) => {
        e.preventDefault();
        clearAlerts();
        const trimmedOtp = otp.trim();
        if (!/^\d{6}$/.test(trimmedOtp)) {
            setError('Please enter a valid 6-digit numeric OTP.');
            return;
        }
        setLoading(true);
        try {
            const response = await verifyConsumerOtp(email.trim(), trimmedOtp);
            if (!response || !response.email || !response.role || !response.token) {
                throw new Error('Incomplete authentication response from server.');
            }
            setSession({
                username: response.email,
                role: response.role,
                token: response.token
            });
            setOtp('');
            navigate(getDefaultRouteForRole(response.role), { replace: true });
        } catch (err: any) {
            if (err.status === 429) {
                setWarning(err.message || 'Maximum OTP attempts exceeded. Please request a new OTP.');
            } else {
                setError(err.message || 'Failed to verify OTP');
            }
        } finally {
            setLoading(false);
        }
    };

    if (user) {
        return (
            <div style={{ maxWidth: '400px', width: '100%', margin: '4rem auto', padding: '0 1rem' }}>
                <Card>
                    <h2 style={{ marginBottom: '1rem' }}>Signed in as {user.username}</h2>
                    <p>Role: <span style={{ fontWeight: 600 }}>{user.role}</span></p>
                    <Button onClick={() => navigate(getDefaultRouteForRole(user.role))} style={{ marginTop: '1rem' }}>
                        Go to Workspace
                    </Button>
                    <Button variant="secondary" onClick={logout} style={{ marginTop: '0.75rem' }}>
                        Logout
                    </Button>
                </Card>
            </div>
        );
    }

    return (
        <div style={{ maxWidth: '400px', width: '100%', margin: '4rem auto', padding: '0 1rem' }}>
            <Card>
                <div style={{ textAlign: 'center', marginBottom: '1.5rem' }}>
                    <h1 style={{ margin: '0 0 0.5rem 0', fontSize: '1.75rem', fontWeight: 600 }}>Consumer Login</h1>
                    <p style={{ color: 'var(--text-secondary)', margin: 0, fontSize: '0.9rem' }}>
                        Log in to view and save your scan history. No password required.
                    </p>
                </div>

                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '0.5rem', marginBottom: '1.5rem' }}>
                    <div style={{
                        padding: '0.5rem 0.65rem',
                        borderRadius: '8px',
                        fontSize: '0.8rem',
                        fontWeight: step === 1 ? 600 : 500,
                        textAlign: 'center',
                        border: step === 1 ? '1px solid var(--primary)' : '1px solid rgba(255,255,255,0.12)',
                        background: step === 1 ? 'rgba(59,130,246,0.18)' : 'rgba(255,255,255,0.03)',
                        color: step === 1 ? 'var(--text-primary)' : 'var(--text-tertiary)'
                    }}>
                        1. Email
                    </div>
                    <div style={{
                        padding: '0.5rem 0.65rem',
                        borderRadius: '8px',
                        fontSize: '0.8rem',
                        fontWeight: step === 2 ? 600 : 500,
                        textAlign: 'center',
                        border: step === 2 ? '1px solid var(--primary)' : '1px solid rgba(255,255,255,0.12)',
                        background: step === 2 ? 'rgba(59,130,246,0.18)' : 'rgba(255,255,255,0.03)',
                        color: step === 2 ? 'var(--text-primary)' : 'var(--text-tertiary)'
                    }}>
                        2. Verify OTP
                    </div>
                </div>

                {error && <Alert type="error" message={error} />}
                {warning && <Alert type="warning" message={warning} />}
                {success && <Alert type="success" message={success} />}

                {step === 1 ? (
                    <form onSubmit={handleRequestOtp}>
                        <Input
                            label="Email Address"
                            type="email"
                            value={email}
                            onChange={(e) => setEmail(e.target.value)}
                            disabled={loading}
                            required
                            placeholder="you@example.com"
                        />
                        <Button type="submit" isLoading={loading}>
                            {loading ? 'Sending OTP...' : 'Send OTP'}
                        </Button>
                    </form>
                ) : (
                    <form onSubmit={handleVerifyOtp}>
                        <Input
                            label="One-Time Password"
                            type="text"
                            inputMode="numeric"
                            maxLength={6}
                            value={otp}
                            onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                            disabled={loading}
                            required
                            placeholder="Enter 6-digit code"
                            style={{ letterSpacing: '2px', textAlign: 'center' }}
                        />
                        <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '1.25rem', textAlign: 'center' }}>
                            Target email: {email}
                        </p>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                            <Button type="submit" isLoading={loading}>
                                {loading ? 'Verifying...' : 'Verify and Log In'}
                            </Button>
                            <Button type="button" variant="secondary" onClick={handleResendOtp} disabled={loading}>
                                Resend OTP
                            </Button>
                            <Button
                                type="button"
                                variant="secondary"
                                onClick={() => { setStep(1); setOtp(''); clearAlerts(); }}
                                disabled={loading}
                            >
                                Use a different email
                            </Button>
                        </div>
                    </form>
                )}
            </Card>
        </div>
    );
};
