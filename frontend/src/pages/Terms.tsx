import React from 'react';
import { Card } from '../components/ui/Card';

export const Terms: React.FC = () => {
    return (
        <div style={{ maxWidth: '800px', margin: '4rem auto', padding: '0 1rem' }}>
            <h1 style={{ marginBottom: '2rem', fontSize: '2rem', fontWeight: 600 }}>Terms &amp; Conditions</h1>
            <Card style={{ padding: '2rem', display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                <section>
                    <h2 style={{ fontSize: '1.25rem', marginBottom: '0.75rem', color: 'var(--text-primary)' }}>1. Service Description</h2>
                    <p style={{ color: 'var(--text-secondary)', margin: 0 }}>PharmaGuard is provided as an academic/demonstration project for blockchain-based pharmaceutical package authentication and provenance verification.</p>
                </section>
                <section>
                    <h2 style={{ fontSize: '1.25rem', marginBottom: '0.75rem', color: 'var(--text-primary)' }}>2. Disclaimer of Warranties</h2>
                    <p style={{ color: 'var(--text-secondary)', margin: 0 }}>This service is provided "as is" for demonstration purposes. The system verifies digital identity and recorded supply-chain provenance; it does not chemically test or scientifically prove the physical contents of any package.</p>
                </section>
                <section>
                    <h2 style={{ fontSize: '1.25rem', marginBottom: '0.75rem', color: 'var(--text-primary)' }}>3. General Applicability</h2>
                    <p style={{ color: 'var(--text-secondary)', margin: 0 }}>These terms are generally applicable to all users interacting with the demonstration. By using the service, you acknowledge its nature as a demonstration project.</p>
                </section>
            </Card>
        </div>
    );
};
