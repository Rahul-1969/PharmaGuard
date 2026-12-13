import React from 'react';
import { Link } from 'react-router-dom';

export const AdminHome: React.FC = () => {
    return (
        <div style={{ maxWidth: '800px', margin: '0 auto' }}>
            <h1 style={{ marginBottom: '2rem' }}>Admin Dashboard</h1>
            
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(250px, 1fr))', gap: '1.5rem' }}>
                <Link to="/admin/reports" style={{ textDecoration: 'none', color: 'inherit' }}>
                    <div style={{
                        padding: '1.5rem',
                        background: 'var(--bg-secondary)',
                        border: '1px solid var(--border-light)',
                        borderRadius: '8px',
                        boxShadow: 'var(--shadow-sm)',
                        transition: 'transform 0.2s',
                        cursor: 'pointer'
                    }}
                    onMouseEnter={(e) => e.currentTarget.style.transform = 'translateY(-2px)'}
                    onMouseLeave={(e) => e.currentTarget.style.transform = 'translateY(0)'}
                    >
                        <h2 style={{ fontSize: '1.25rem', marginBottom: '0.5rem', color: 'var(--text-primary)' }}>Consumer Reports</h2>
                        <p style={{ color: 'var(--text-secondary)' }}>Review and manage reports submitted by consumers.</p>
                    </div>
                </Link>

                <Link to="/admin/users" style={{ textDecoration: 'none', color: 'inherit' }}>
                    <div style={{
                        padding: '1.5rem',
                        background: 'var(--bg-secondary)',
                        border: '1px solid var(--border-light)',
                        borderRadius: '8px',
                        boxShadow: 'var(--shadow-sm)',
                        transition: 'transform 0.2s',
                        cursor: 'pointer'
                    }}
                    onMouseEnter={(e) => e.currentTarget.style.transform = 'translateY(-2px)'}
                    onMouseLeave={(e) => e.currentTarget.style.transform = 'translateY(0)'}
                    >
                        <h2 style={{ fontSize: '1.25rem', marginBottom: '0.5rem', color: 'var(--text-primary)' }}>User Management</h2>
                        <p style={{ color: 'var(--text-secondary)' }}>View and enable or disable system users.</p>
                    </div>
                </Link>

                <Link to="/admin/audit" style={{ textDecoration: 'none', color: 'inherit' }}>
                    <div style={{
                        padding: '1.5rem',
                        background: 'var(--bg-secondary)',
                        border: '1px solid var(--border-light)',
                        borderRadius: '8px',
                        boxShadow: 'var(--shadow-sm)',
                        transition: 'transform 0.2s',
                        cursor: 'pointer'
                    }}
                    onMouseEnter={(e) => e.currentTarget.style.transform = 'translateY(-2px)'}
                    onMouseLeave={(e) => e.currentTarget.style.transform = 'translateY(0)'}
                    >
                        <h2 style={{ fontSize: '1.25rem', marginBottom: '0.5rem', color: 'var(--text-primary)' }}>Provenance Audit</h2>
                        <p style={{ color: 'var(--text-secondary)' }}>Perform detailed audits on package provenance and history.</p>
                    </div>
                </Link>
            </div>
        </div>
    );
};
