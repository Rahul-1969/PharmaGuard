import React from 'react';
import { Card } from '../components/ui/Card';

export const PrivacyPolicy: React.FC = () => {
    return (
        <div style={{ maxWidth: '800px', margin: '4rem auto', padding: '0 1rem' }}>
            <h1 style={{ marginBottom: '2rem', fontSize: '2rem', fontWeight: 600 }}>Privacy Policy</h1>
            <Card style={{ padding: '2rem', display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                <section>
                    <h2 style={{ fontSize: '1.25rem', marginBottom: '0.75rem', color: 'var(--text-primary)' }}>1. Entity Description</h2>
                    <p style={{ color: 'var(--text-secondary)', margin: 0 }}>This application is operated as the <strong>PharmaGuard Demonstration Project</strong>.</p>
                </section>
                <section>
                    <h2 style={{ fontSize: '1.25rem', marginBottom: '0.75rem', color: 'var(--text-primary)' }}>2. Data Categories Collected</h2>
                    <p style={{ color: 'var(--text-secondary)', margin: 0 }}>We collect the following categories of information:</p>
                    <ul style={{ color: 'var(--text-secondary)', marginLeft: '1.5rem', marginTop: '0.5rem', marginBottom: 0, display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
                        <li><strong>Authentication data:</strong> Email addresses, usernames, roles, and hashed passwords.</li>
                        <li><strong>Scan histories:</strong> Package scan histories associated with a user account.</li>
                        <li><strong>Consumer reports:</strong> Optional, voluntarily submitted consumer report data (descriptions, photos, and contact information like phone/email).</li>
                    </ul>
                </section>
                <section>
                    <h2 style={{ fontSize: '1.25rem', marginBottom: '0.75rem', color: 'var(--text-primary)' }}>3. Data Retention</h2>
                    <p style={{ color: 'var(--text-secondary)', margin: 0 }}>No data deletion or retention-limiting mechanism is currently implemented. Data persists in the system database indefinitely.</p>
                </section>
                <section>
                    <h2 style={{ fontSize: '1.25rem', marginBottom: '0.75rem', color: 'var(--text-primary)' }}>4. Contact Information</h2>
                    <p style={{ color: 'var(--text-secondary)', margin: 0 }}>As this is a demonstration project, no dedicated privacy contact is currently configured.</p>
                </section>
            </Card>
        </div>
    );
};
