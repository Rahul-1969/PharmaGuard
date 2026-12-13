import React from 'react';

interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
    variant?: 'primary' | 'secondary' | 'danger';
    isLoading?: boolean;
}

export const Button: React.FC<ButtonProps> = ({ 
    children, 
    variant = 'primary', 
    isLoading = false, 
    disabled, 
    style, 
    ...props 
}) => {
    const baseStyle: React.CSSProperties = {
        padding: '0.75rem 1.5rem',
        borderRadius: '10px',
        fontSize: '1rem',
        fontWeight: 500,
        cursor: (disabled || isLoading) ? 'not-allowed' : 'pointer',
        opacity: (disabled || isLoading) ? 0.55 : 1,
        transition: 'all 0.2s ease',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        gap: '0.5rem',
        width: '100%',
        ...style,
    };

    const variantStyles: Record<string, React.CSSProperties> = {
        /* Clean restrained accent blue */
        primary: {
            background: 'rgba(59,130,246,0.55)',
            backdropFilter: 'blur(12px) saturate(110%)',
            WebkitBackdropFilter: 'blur(12px) saturate(110%)',
            color: '#fff',
            border: '1px solid rgba(255, 255, 255, 0.20)',
            boxShadow: '0 6px 20px rgba(0, 0, 0, 0.18), inset 0 1px 0 rgba(255, 255, 255, 0.25)',
        },
        /* Level 3 — Milky inner glass */
        secondary: {
            background: 'linear-gradient(180deg, rgba(255,255,255,0.15), rgba(255,255,255,0.09))',
            color: 'var(--text-primary)',
            border: '1px solid rgba(255, 255, 255, 0.22)',
            backdropFilter: 'blur(16px) saturate(110%)',
            WebkitBackdropFilter: 'blur(16px) saturate(110%)',
            boxShadow: '0 8px 24px rgba(0, 0, 0, 0.15), inset 0 1px 0 rgba(255,255,255,0.18)',
        },
        danger: {
            background: '#ef4444',
            color: '#fff',
            border: '1px solid rgba(255, 255, 255, 0.12)',
            boxShadow: '0 2px 12px rgba(0, 0, 0, 0.35)',
        }
    };

    const mergedStyle = { ...baseStyle, ...variantStyles[variant] };

    return (
        <button 
            disabled={disabled || isLoading} 
            style={mergedStyle} 
            onMouseEnter={(e) => {
                if (!disabled && !isLoading) {
                    if (variant === 'primary') e.currentTarget.style.background = 'rgba(59,130,246,0.70)';
                    if (variant === 'secondary') e.currentTarget.style.background = 'linear-gradient(180deg, rgba(255,255,255,0.20), rgba(255,255,255,0.12))';
                    if (variant === 'danger') e.currentTarget.style.background = '#dc2626';
                    e.currentTarget.style.transform = 'translateY(-1px)';
                    e.currentTarget.style.boxShadow = '0 8px 25px rgba(0, 0, 0, 0.25), inset 0 1px 0 rgba(255, 255, 255, 0.30)';
                }
            }}
            onMouseLeave={(e) => {
                if (!disabled && !isLoading) {
                    if (variant === 'primary') e.currentTarget.style.background = 'rgba(59,130,246,0.55)';
                    if (variant === 'secondary') e.currentTarget.style.background = 'linear-gradient(180deg, rgba(255,255,255,0.15), rgba(255,255,255,0.09))';
                    if (variant === 'danger') e.currentTarget.style.background = '#ef4444';
                    e.currentTarget.style.transform = 'translateY(0)';
                    e.currentTarget.style.boxShadow = variantStyles[variant].boxShadow as string;
                }
            }}
            {...props}
        >
            {isLoading && (
                <div style={{
                    width: '1rem',
                    height: '1rem',
                    border: '2px solid rgba(255,255,255,0.3)',
                    borderTopColor: '#fff',
                    borderRadius: '50%',
                    animation: 'spin 1s linear infinite'
                }} />
            )}
            {children}
            <style>
                {`
                @keyframes spin {
                    to { transform: rotate(360deg); }
                }
                `}
            </style>
        </button>
    );
};

