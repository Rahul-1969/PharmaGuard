import React from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import { Card } from '../components/ui/Card';
import { Icon } from '../components/ui/Icon';

export const Dashboard: React.FC = () => {
    const { user } = useAuth();
    const navigate = useNavigate();

    if (!user) return null;

    const role = user.role;

    const actions = [
        {
            title: 'Manufacturer Packages',
            description: 'View packages registered under your organization and check live ledger status.',
            path: '/manufacturer/dashboard',
            roles: ['MANUFACTURER'],
            icon: <Icon name="factory" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Manufacturer Complaints',
            description: 'Review consumer reports linked to your organization packages.',
            path: '/manufacturer/reports',
            roles: ['MANUFACTURER'],
            icon: <Icon name="warning" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Escalated Reports',
            description: 'Review escalated consumer complaints and record regulatory review notes.',
            path: '/authority/reports',
            roles: ['AUTHORITY'],
            icon: <Icon name="shield" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Admin Console',
            description: 'Manage consumer reports, system users, and provenance audits.',
            path: '/admin',
            roles: ['ADMIN'],
            icon: <Icon name="shield" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Scan History',
            description: 'Review packages previously verified under your consumer account.',
            path: '/consumer/history',
            roles: ['CONSUMER'],
            icon: <Icon name="clock" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Create Package',
            description: 'Register a new pharmaceutical package on the blockchain.',
            path: '/package/create',
            roles: ['MANUFACTURER'],
            icon: <Icon name="package" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Transfer Package',
            description: 'Transfer ownership of a package to the next supply chain entity.',
            path: '/package/transfer',
            roles: ['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY'],
            icon: <Icon name="truck" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Update State',
            description: 'Update the condition or status of a package.',
            path: '/package/update',
            roles: ['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'ADMIN'],
            icon: <Icon name="link" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Query Package',
            description: 'View the complete history and current status of a package.',
            path: '/package/query',
            roles: ['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'AUTHORITY', 'ADMIN'],
            icon: <Icon name="search" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Verify Package',
            description: 'Verify authenticity, expiry, and recall status.',
            path: '/packages/verify',
            roles: ['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'CONSUMER', 'AUTHORITY', 'ADMIN'],
            icon: <Icon name="success" size={40} color="rgba(255,255,255,0.65)" />
        },
        {
            title: 'Scan Package',
            description: 'Scan a QR code to quickly verify a package.',
            path: '/scan',
            roles: ['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'CONSUMER', 'ADMIN'],
            icon: <Icon name="camera" size={40} color="rgba(255,255,255,0.65)" />
        }
    ];

    const availableActions = actions.filter(action => action.roles.includes(role));

    return (
        <div>
            <div style={{ marginBottom: '2rem' }}>
                <h1 style={{ fontSize: '2.5rem', marginBottom: '0.5rem' }}>Dashboard</h1>
                <p style={{ fontSize: '1.1rem', color: 'var(--text-secondary)' }}>
                    Welcome back, {user.username}. Here are your available actions as a <strong style={{ color: 'var(--text-primary)' }}>{role}</strong>.
                </p>
            </div>

            <div style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))',
                gap: '1.5rem'
            }}>
                {availableActions.map((action, index) => (
                    <div
                        key={index}
                        onClick={() => navigate(action.path)}
                        style={{ textDecoration: 'none', color: 'inherit', display: 'block', cursor: 'pointer' }}
                    >
                        <Card style={{ 
                            height: '100%',
                            transition: 'transform 0.2s, box-shadow 0.2s',
                        }}
                        onMouseEnter={(e) => {
                            e.currentTarget.style.transform = 'translateY(-5px)';
                            e.currentTarget.style.boxShadow = 'var(--shadow-lg)';
                            e.currentTarget.style.borderColor = 'var(--border-focus)';
                        }}
                        onMouseLeave={(e) => {
                            e.currentTarget.style.transform = 'translateY(0)';
                            e.currentTarget.style.boxShadow = 'var(--shadow-md)';
                            e.currentTarget.style.borderColor = 'var(--border-light)';
                        }}>
                            <div style={{ marginBottom: '1rem' }}>{action.icon}</div>
                            <h3 style={{ fontSize: '1.25rem', marginBottom: '0.5rem', color: 'var(--text-primary)' }}>{action.title}</h3>
                            <p style={{ margin: 0, color: 'var(--text-secondary)', lineHeight: '1.5' }}>{action.description}</p>
                        </Card>
                    </div>
                ))}
            </div>
        </div>
    );
};

