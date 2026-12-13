import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import QRScanner from '../components/QRScanner';
import { Card } from '../components/ui/Card';
import { Button } from '../components/ui/Button';

const ScanPackage: React.FC = () => {
    const navigate = useNavigate();
    const [scanError, setScanError] = useState<string | null>(null);

    const handleScanSuccess = (packageId: string) => {
        navigate(`/packages/verify?packageId=${encodeURIComponent(packageId)}`);
    };

    const handleScanFailure = (error: string) => {
        setScanError(error);
    };

    return (
        <div style={{ maxWidth: '600px', margin: '0 auto' }}>
            <div style={{ marginBottom: '2rem', textAlign: 'center' }}>
                <h1 style={{ fontSize: '2rem', marginBottom: '0.5rem' }}>Scan Package QR</h1>
                <p style={{ color: 'var(--text-secondary)' }}>Point your camera at the PharmaGuard QR code to verify authenticity instantly.</p>
            </div>

            <Card style={{ padding: '0', overflow: 'hidden' }}>
                <div style={{ background: '#000', position: 'relative' }}>
                    <QRScanner 
                        onScanSuccess={handleScanSuccess} 
                        onScanFailure={handleScanFailure} 
                    />
                    
                    {/* Overlay for scanning visual */}
                    <div style={{
                        position: 'absolute',
                        top: '50%',
                        left: '50%',
                        transform: 'translate(-50%, -50%)',
                        width: '250px',
                        height: '250px',
                        border: '2px solid rgba(255, 255, 255, 0.5)',
                        borderRadius: '20px',
                        boxShadow: '0 0 0 4000px rgba(0, 0, 0, 0.5)',
                        pointerEvents: 'none'
                    }}>
                        <div style={{
                            position: 'absolute',
                            top: 0,
                            left: 0,
                            right: 0,
                            height: '2px',
                            background: 'var(--primary)',
                            boxShadow: '0 0 10px var(--primary)',
                            animation: 'scan 2s infinite linear'
                        }}></div>
                    </div>
                </div>

                {scanError && (
                    <div style={{ padding: '1rem', background: 'var(--danger-bg)', color: 'var(--danger)', textAlign: 'center', borderTop: '1px solid var(--danger)' }}>
                        {scanError}
                    </div>
                )}
                
                <div style={{ padding: '1.5rem', textAlign: 'center', borderTop: '1px solid var(--border-light)' }}>
                    <p style={{ margin: '0 0 1rem 0', color: 'var(--text-secondary)' }}>Having trouble scanning?</p>
                    <Button variant="secondary" onClick={() => navigate('/packages/verify')} style={{ width: 'auto' }}>
                        Enter ID Manually
                    </Button>
                </div>
            </Card>

            <style>{`
                @keyframes scan {
                    0% { top: 0; }
                    50% { top: 100%; }
                    100% { top: 0; }
                }
            `}</style>
        </div>
    );
};

export default ScanPackage;
