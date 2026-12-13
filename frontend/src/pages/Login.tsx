import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { getDefaultRouteForRole, useAuth } from '../hooks/useAuth';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Alert } from '../components/ui/Alert';
import { Icon } from '../components/ui/Icon';

export const Login = () => {
    const { requestSupplyChainOtp, verifySupplyChainOtp, user, logout } = useAuth();
    const navigate = useNavigate();

    const [username, setUsername] = useState('');
    const [password, setPassword] = useState('');
    const [showPassword, setShowPassword] = useState(false);
    const [otp, setOtp] = useState('');
    const [step, setStep] = useState<'credentials' | 'otp'>('credentials');
    const [error, setError] = useState<string | null>(null);
    const [warning, setWarning] = useState<string | null>(null);
    const [success, setSuccess] = useState<string | null>(null);
    const [isLoading, setIsLoading] = useState(false);

    const clearAlerts = () => {
        setError(null);
        setWarning(null);
        setSuccess(null);
    };

    const handleCredentialsSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        clearAlerts();

        const trimmedUsername = username.trim();
        if (!trimmedUsername || !password) {
            setError('Username and password are required.');
            return;
        }

        setIsLoading(true);

        try {
            const res = await requestSupplyChainOtp(trimmedUsername, password);
            if (!res.otpRequired) {
                setError('Unexpected authentication response from server.');
                return;
            }
            setOtp('');
            setShowPassword(false);
            setStep('otp');
            setSuccess(res.message || 'Verification code sent to your registered email.');
        } catch (err: any) {
            if (err.status === 429) {
                setWarning(err.message || 'Too many verification code requests. Please wait and try again.');
            } else {
                setError(err.message || 'Login failed');
            }
        } finally {
            setIsLoading(false);
        }
    };

    const handleVerifyOtp = async (e: React.FormEvent) => {
        e.preventDefault();
        clearAlerts();

        const trimmedOtp = otp.trim();
        if (!/^\d{6}$/.test(trimmedOtp)) {
            setError('Please enter a valid 6-digit numeric verification code.');
            return;
        }

        setIsLoading(true);

        try {
            const authUser = await verifySupplyChainOtp(username.trim(), trimmedOtp);
            setPassword('');
            setOtp('');
            setShowPassword(false);
            navigate(getDefaultRouteForRole(authUser.role), { replace: true });
        } catch (err: any) {
            if (err.status === 429) {
                setWarning(err.message || 'Maximum OTP attempts exceeded. Please request a new code.');
            } else {
                setError(err.message || 'Invalid or expired OTP');
            }
        } finally {
            setIsLoading(false);
        }
    };

    const handleResendOtp = async () => {
        clearAlerts();
        if (!password) {
            setStep('credentials');
            setOtp('');
            setError('Please re-enter your credentials to request a new code.');
            return;
        }
        setIsLoading(true);
        try {
            const res = await requestSupplyChainOtp(username.trim(), password);
            setOtp('');
            setSuccess(res.message || 'A new verification code has been sent to your registered email.');
        } catch (err: any) {
            if (err.status === 429) {
                setWarning(err.message || 'Too many verification code requests. Please wait before trying again.');
            } else {
                setError(err.message || 'Failed to resend OTP');
            }
        } finally {
            setIsLoading(false);
        }
    };

    const handleBackToCredentials = () => {
        setStep('credentials');
        setOtp('');
        setPassword('');
        setShowPassword(false);
        clearAlerts();
    };

    if (user) {
        return (
            <div style={{ maxWidth: '400px', width: '100%', margin: '2rem auto', padding: '0 1rem' }}>
                <Card>
                    <h2 style={{ marginBottom: '1rem' }}>Welcome, {user.username}!</h2>
                    <p>Role: <span style={{ fontWeight: 600 }}>{user.role}</span></p>
                    <Button onClick={() => navigate(getDefaultRouteForRole(user.role))} style={{ marginTop: '1rem' }}>
                        Go to Workspace
                    </Button>
                    <Button variant="secondary" onClick={logout} style={{ marginTop: '0.75rem' }}>Logout</Button>
                </Card>
            </div>
        );
    }

    return (
        <div style={{ maxWidth: '400px', width: '100%', margin: '2rem auto', padding: '0 1rem' }}>
            <Card>
                <div style={{ textAlign: 'center', marginBottom: '1.5rem' }}>
                    <div style={{ marginBottom: '1.5rem', opacity: 0.9 }}>
                        <Icon name="shield" size={48} color="var(--primary)" />
                    </div>
                    <h1 style={{ fontSize: '1.75rem', marginBottom: '0.5rem', color: 'var(--text-primary)' }}>Supply Chain Login</h1>
                    <p style={{ color: 'var(--text-secondary)', marginBottom: 0 }}>
                        {step === 'credentials'
                            ? 'Sign in to access the PharmaGuard authorized network.'
                            : `Enter the 6-digit code sent to the registered email for ${username}.`}
                    </p>
                </div>

                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '0.5rem', marginBottom: '1.5rem' }}>
                    <div style={{
                        padding: '0.5rem 0.65rem',
                        borderRadius: '8px',
                        fontSize: '0.8rem',
                        fontWeight: step === 'credentials' ? 600 : 500,
                        textAlign: 'center',
                        border: step === 'credentials' ? '1px solid var(--primary)' : '1px solid rgba(255,255,255,0.12)',
                        background: step === 'credentials' ? 'rgba(59,130,246,0.18)' : 'rgba(255,255,255,0.03)',
                        color: step === 'credentials' ? 'var(--text-primary)' : 'var(--text-tertiary)'
                    }}>
                        1. Credentials
                    </div>
                    <div style={{
                        padding: '0.5rem 0.65rem',
                        borderRadius: '8px',
                        fontSize: '0.8rem',
                        fontWeight: step === 'otp' ? 600 : 500,
                        textAlign: 'center',
                        border: step === 'otp' ? '1px solid var(--primary)' : '1px solid rgba(255,255,255,0.12)',
                        background: step === 'otp' ? 'rgba(59,130,246,0.18)' : 'rgba(255,255,255,0.03)',
                        color: step === 'otp' ? 'var(--text-primary)' : 'var(--text-tertiary)'
                    }}>
                        2. Verify OTP
                    </div>
                </div>

                {error && <Alert type="error" message={error} />}
                {warning && <Alert type="warning" message={warning} />}
                {success && <Alert type="success" message={success} />}

                {step === 'credentials' ? (
                    <form onSubmit={handleCredentialsSubmit}>
                        <Input
                            label="Username"
                            type="text"
                            value={username}
                            onChange={(e) => setUsername(e.target.value)}
                            disabled={isLoading}
                            required
                            placeholder="Enter your username"
                        />

                        <Input
                            label="Password"
                            type={showPassword ? 'text' : 'password'}
                            value={password}
                            onChange={(e) => setPassword(e.target.value)}
                            disabled={isLoading}
                            required
                            placeholder="Enter your password"
                            rightElement={(
                                <button
                                    type="button"
                                    onClick={() => setShowPassword(prev => !prev)}
                                    disabled={isLoading}
                                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                                    style={{
                                        background: 'rgba(255,255,255,0.08)',
                                        border: '1px solid rgba(255,255,255,0.16)',
                                        borderRadius: '6px',
                                        color: 'var(--text-secondary)',
                                        fontSize: '0.75rem',
                                        fontWeight: 600,
                                        padding: '0.25rem 0.5rem',
                                        cursor: isLoading ? 'not-allowed' : 'pointer'
                                    }}
                                >
                                    {showPassword ? 'Hide' : 'Show'}
                                </button>
                            )}
                        />

                        <div style={{ marginTop: '2rem' }}>
                            <Button type="submit" isLoading={isLoading}>
                                {isLoading ? 'Authenticating...' : 'Continue'}
                            </Button>
                        </div>
                    </form>
                ) : (
                    <form onSubmit={handleVerifyOtp}>
                        <Input
                            label="Verification Code (OTP)"
                            type="text"
                            inputMode="numeric"
                            maxLength={6}
                            value={otp}
                            onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                            disabled={isLoading}
                            required
                            placeholder="Enter 6-digit code"
                            style={{ letterSpacing: '2px', textAlign: 'center' }}
                        />

                        <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem', marginTop: '1.5rem' }}>
                            <Button type="submit" isLoading={isLoading}>
                                {isLoading ? 'Verifying...' : 'Verify and Sign In'}
                            </Button>
                            <Button
                                type="button"
                                variant="secondary"
                                onClick={handleResendOtp}
                                disabled={isLoading}
                            >
                                Resend OTP
                            </Button>
                            <Button
                                type="button"
                                variant="secondary"
                                onClick={handleBackToCredentials}
                                disabled={isLoading}
                            >
                                Use a different account
                            </Button>
                        </div>
                    </form>
                )}
            </Card>
        </div>
    );
};

