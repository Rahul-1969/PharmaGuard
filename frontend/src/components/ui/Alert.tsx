import React from 'react';
import { Icon } from './Icon';

interface AlertProps {
    type: 'success' | 'error' | 'warning' | 'info';
    message: string;
}

export const Alert: React.FC<AlertProps> = ({ type, message }) => {
    const typeStyles = {
        success: { color: 'var(--success)', bg: 'rgba(52, 211, 153, 0.08)', border: 'rgba(52,211,153,0.30)', icon: <Icon name="success" size={20} /> },
        error:   { color: 'var(--danger)',  bg: 'rgba(248, 113, 113, 0.08)', border: 'rgba(248,113,113,0.30)', icon: <Icon name="error" size={20} /> },
        warning: { color: 'var(--warning)', bg: 'rgba(251, 191, 36, 0.08)',  border: 'rgba(251,191,36,0.30)',  icon: <Icon name="warning" size={20} /> },
        /* Neutral info — no indigo/purple */
        info:    { color: 'var(--text-secondary)', bg: 'rgba(255,255,255,0.05)', border: 'rgba(255,255,255,0.14)', icon: <Icon name="info" size={20} /> }
    };

    const style = typeStyles[type];

    return (
        <div style={{
            display: 'flex',
            alignItems: 'center',
            gap: '0.75rem',
            padding: '1rem 1.25rem',
            background: style.bg,
            border: `1px solid ${style.border}`,
            backdropFilter: 'blur(16px)',
            WebkitBackdropFilter: 'blur(16px)',
            borderRadius: '10px',
            color: style.color,
            fontSize: '0.9rem',
            fontWeight: 500,
            marginBottom: '1rem'
        }}>
            <span style={{ fontSize: '1.25rem' }}>{style.icon}</span>
            <span>{message}</span>
        </div>
    );
};
