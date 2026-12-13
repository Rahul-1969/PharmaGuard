import React from 'react';

interface CardProps extends React.HTMLAttributes<HTMLDivElement> {
    children: React.ReactNode;
}

export const Card: React.FC<CardProps> = ({ children, style, ...props }) => {
    return (
        <div style={{
            /* Level 2 — Milky translucent glass, clearly visible surface */
            background: 'linear-gradient(180deg, rgba(255,255,255,0.22), rgba(255,255,255,0.15))',
            borderRadius: '16px',
            padding: '2rem',
            border: '1px solid rgba(255, 255, 255, 0.22)',
            /* Soft ambient drop shadow + subtle top inset for glass edge */
            boxShadow: '0 12px 35px rgba(0,0,0,0.16), inset 0 1px 0 rgba(255, 255, 255, 0.18)',
            /* Moderate blur so background shapes remain recognizable */
            backdropFilter: 'blur(16px) saturate(110%)',
            WebkitBackdropFilter: 'blur(16px) saturate(110%)',
            ...style
        }} {...props}>
            {children}
        </div>
    );
};

