import React from 'react';

interface StatusBadgeProps {
    status: string;
    type: 'success' | 'warning' | 'danger' | 'neutral';
}

export const StatusBadge: React.FC<StatusBadgeProps> = ({ status, type }) => {
    const typeStyles = {
        success: { color: '#ffffff', bg: '#10b981', border: '#10b981' },
        warning: { color: '#ffffff', bg: '#f59e0b', border: '#f59e0b' },
        danger: { color: '#ffffff', bg: '#ef4444', border: '#ef4444' },
        neutral: { color: '#ffffff', bg: '#64748b', border: '#64748b' }
    };

    const style = typeStyles[type];

    return (
        <div style={{
            display: 'inline-flex',
            alignItems: 'center',
            padding: '0.25rem 0.75rem',
            background: style.bg,
            border: `1px solid ${style.border}`,
            borderRadius: '8px',
            fontSize: '0.75rem',
            fontWeight: 700,
            color: style.color,
            textTransform: 'uppercase',
            letterSpacing: '0.05em'
        }}>
            {status}
        </div>
    );
};
