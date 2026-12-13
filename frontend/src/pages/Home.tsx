import { useNavigate } from 'react-router-dom';
import { Card } from '../components/ui/Card';
import { Button } from '../components/ui/Button';
import { Icon } from '../components/ui/Icon';

export const Home = () => {
    const navigate = useNavigate();

    return (
        <div style={{ padding: '2rem 0' }}>
            <div style={{ textAlign: 'center', marginBottom: '4rem', marginTop: '2rem' }}>
                <h1 style={{ fontSize: '3.5rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '1rem' }}>
                    Pharmaceutical <span style={{ color: 'rgba(255,255,255,0.70)' }}>Provenance</span> & Verification
                </h1>
                <p style={{ fontSize: '1.25rem', color: 'var(--text-secondary)', maxWidth: '700px', margin: '0 auto' }}>
                    Verify package identity, supply-chain provenance, expiry, and recall status through a blockchain-backed verification system.
                </p>
                <div style={{ display: 'flex', gap: '1rem', justifyContent: 'center', marginTop: '2.5rem' }}>
                    <Button onClick={() => navigate('/scan')} style={{ width: 'auto', padding: '1rem 2rem', fontSize: '1.1rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <Icon name="camera" size={20} color="rgba(255,255,255,0.85)" /> Scan Package
                    </Button>
                    <Button variant="secondary" onClick={() => navigate('/packages/verify')} style={{ width: 'auto', padding: '1rem 2rem', fontSize: '1.1rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <Icon name="search" size={20} color="rgba(255,255,255,0.85)" /> Enter Package ID
                    </Button>
                </div>
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '2rem', marginTop: '4rem' }}>
                <Card style={{ textAlign: 'center', background: 'linear-gradient(180deg, rgba(255,255,255,0.15), rgba(255,255,255,0.10))' }}>
                    <div style={{ marginBottom: '1rem', opacity: 0.9 }}>
                        <Icon name="lock" size={40} color="rgba(255,255,255,0.65)" />
                    </div>
                    <h3 style={{ fontSize: '1.25rem', marginBottom: '0.5rem' }}>Anti-Counterfeit</h3>
                    <p>Detect cloned package identities and unauthorized supply-chain transfers.</p>
                </Card>
                <Card style={{ textAlign: 'center', background: 'linear-gradient(180deg, rgba(255,255,255,0.15), rgba(255,255,255,0.10))' }}>
                    <div style={{ marginBottom: '1rem', opacity: 0.9 }}>
                        <Icon name="clock" size={40} color="rgba(255,255,255,0.65)" />
                    </div>
                    <h3 style={{ fontSize: '1.25rem', marginBottom: '0.5rem' }}>Expiry & Recalls</h3>
                    <p>Instantly check if a package is expired or part of an active manufacturer recall.</p>
                </Card>
                <Card style={{ textAlign: 'center', background: 'linear-gradient(180deg, rgba(255,255,255,0.15), rgba(255,255,255,0.10))' }}>
                    <div style={{ marginBottom: '1rem', opacity: 0.9 }}>
                        <Icon name="link" size={40} color="rgba(255,255,255,0.65)" />
                    </div>
                    <h3 style={{ fontSize: '1.25rem', marginBottom: '0.5rem' }}>Blockchain-Backed Provenance</h3>
                    <p>Immutable provenance records from the manufacturer to the pharmacy.</p>
                </Card>
            </div>
        </div>
    );
};
