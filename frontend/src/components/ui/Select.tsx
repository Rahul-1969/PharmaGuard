import React from 'react';

interface SelectProps extends React.SelectHTMLAttributes<HTMLSelectElement> {
    label: string;
    error?: string;
    options: { value: string; label: string }[];
}

export const Select: React.FC<SelectProps> = ({ label, error, options, style, ...props }) => {
    return (
        <div style={{ marginBottom: '1.25rem', width: '100%' }}>
            <label style={{ 
                display: 'block', 
                marginBottom: '0.4rem', 
                fontWeight: 500, 
                fontSize: '0.85rem',
                color: 'var(--text-secondary)'
            }}>
                {label}
                <span style={{ color: 'var(--danger)', marginLeft: '0.2rem' }}>*</span>
            </label>
            <select 
                style={{
                    width: '100%',
                    padding: '0.75rem 1rem',
                    borderRadius: '8px',
                    border: `1px solid ${error ? 'var(--danger)' : 'rgba(255, 255, 255, 0.14)'}`,
                    /* Level 3 — recessed glass surface */
                    background: 'rgba(255, 255, 255, 0.12)',
                    backdropFilter: 'blur(12px) saturate(110%)',
                    WebkitBackdropFilter: 'blur(12px) saturate(110%)',
                    color: 'var(--text-primary)',
                    fontSize: '0.95rem',
                    outline: 'none',
                    boxSizing: 'border-box',
                    cursor: 'pointer',
                    transition: 'border-color 0.2s, box-shadow 0.2s',
                    boxShadow: 'inset 0 2px 8px rgba(0,0,0,0.25), inset 0 1px 2px rgba(255,255,255,0.06)',
                    ...style
                }}
                onFocus={(e) => {
                    if (!error) {
                        e.target.style.borderColor = 'rgba(255, 255, 255, 0.35)';
                        e.target.style.boxShadow = 'inset 0 2px 4px rgba(0,0,0,0.20), 0 0 0 2px rgba(255,255,255,0.06)';
                    }
                }}
                onBlur={(e) => {
                    if (!error) {
                        e.target.style.borderColor = 'rgba(255, 255, 255, 0.14)';
                        e.target.style.boxShadow = 'inset 0 2px 8px rgba(0,0,0,0.25), inset 0 1px 2px rgba(255,255,255,0.06)';
                    }
                }}
                {...props}
            >
                {options.map(opt => (
                    <option key={opt.value} value={opt.value} style={{ background: '#1a1a1c', color: '#eef0f4' }}>{opt.label}</option>
                ))}
            </select>
            {error && <div style={{ color: 'var(--danger)', fontSize: '0.8rem', marginTop: '0.4rem' }}>{error}</div>}
        </div>
    );
};
