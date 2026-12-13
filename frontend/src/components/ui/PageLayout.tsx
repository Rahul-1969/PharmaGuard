import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { Icon } from './Icon';

interface PageLayoutProps {
    children: React.ReactNode;
}

export const PageLayout: React.FC<PageLayoutProps> = ({ children }) => {
    const { user, logout } = useAuth();
    const navigate = useNavigate();

    const handleLogout = () => {
        navigate('/', { replace: true });
        React.startTransition(() => {
            logout();
        });
    };

    return (
        <div style={{ minHeight: '100vh', display: 'flex', flexDirection: 'column' }}>
            <header style={{ 
                /* Level 4 — floating glass sheet */
                background: 'rgba(255,255,255,0.03)',
                backdropFilter: 'blur(16px) saturate(110%)',
                WebkitBackdropFilter: 'blur(16px) saturate(110%)',
                borderBottom: '1px solid rgba(255, 255, 255, 0.08)',
                padding: '1rem 0',
                position: 'sticky',
                top: 0,
                zIndex: 100,
                boxShadow: '0 6px 24px rgba(0,0,0,0.12)'
            }}>
                <div className="container" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '1rem' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '2rem', flexWrap: 'wrap' }}>
                        <Link to="/" style={{ 
                            fontSize: '1.25rem', 
                            fontWeight: 600, 
                            color: 'var(--text-primary)',
                            display: 'flex', 
                            alignItems: 'center', 
                            gap: '0.5rem' 
                        }}>
                            <Icon name="shield" size={24} color="var(--primary)" />
                            PharmaGuard
                        </Link>
                        <nav style={{ display: 'flex', gap: '1.25rem', marginLeft: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
                            <Link to="/packages/verify" style={{ color: 'var(--text-secondary)', fontWeight: 500 }}>Verify</Link>
                            <Link to="/scan" style={{ color: 'var(--text-secondary)', fontWeight: 500 }}>Scan</Link>
                            {user && <Link to="/dashboard" style={{ color: 'var(--primary)', fontWeight: 500 }}>Dashboard</Link>}
                            {user?.role === 'MANUFACTURER' && (
                                <>
                                    <Link to="/manufacturer/dashboard" style={{ color: 'var(--text-secondary)', fontWeight: 500 }}>My Packages</Link>
                                    <Link to="/manufacturer/reports" style={{ color: 'var(--text-secondary)', fontWeight: 500 }}>Complaints</Link>
                                </>
                            )}
                            {user?.role === 'AUTHORITY' && (
                                <Link to="/authority/reports" style={{ color: 'var(--text-secondary)', fontWeight: 500 }}>Escalated Reports</Link>
                            )}
                            {user?.role === 'CONSUMER' && (
                                <Link to="/consumer/history" style={{ color: 'var(--text-secondary)', fontWeight: 500 }}>Scan History</Link>
                            )}
                            {user?.role === 'ADMIN' && (
                                <Link to="/admin" style={{ color: 'rgba(248, 113, 113, 0.85)', fontWeight: 500 }}>Admin</Link>
                            )}
                        </nav>
                    </div>

                    <div>
                        {user ? (
                            <div style={{ display: 'flex', alignItems: 'center', gap: '1rem' }}>
                                <div style={{ textAlign: 'right' }}>
                                    <div style={{ fontSize: '0.85rem', fontWeight: 500, color: 'var(--text-secondary)' }}>{user.username}</div>
                                    <div style={{ fontSize: '0.75rem', color: 'var(--text-tertiary)', textTransform: 'uppercase' }}>{user.role}</div>
                                </div>
                                <button 
                                    onClick={handleLogout}
                                    style={{
                                        padding: '0.5rem 1rem',
                                        background: 'rgba(255, 255, 255, 0.05)',
                                        border: '1px solid var(--glass-border)',
                                        borderRadius: '6px',
                                        color: 'var(--text-primary)',
                                        fontSize: '0.85rem',
                                        fontWeight: 600,
                                        cursor: 'pointer',
                                        transition: 'all 0.2s'
                                    }}
                                    onMouseEnter={(e) => e.currentTarget.style.background = 'rgba(255, 255, 255, 0.1)'}
                                    onMouseLeave={(e) => e.currentTarget.style.background = 'rgba(255, 255, 255, 0.05)'}
                                >
                                    Logout
                                </button>
                            </div>
                        ) : (
                            <div style={{ display: 'flex', alignItems: 'center', gap: '1rem', flexWrap: 'wrap' }}>
                                <Link to="/consumer/login" style={{ color: 'var(--text-secondary)', fontWeight: 500 }}>
                                    Consumer Login
                                </Link>
                                <Link to="/login" style={{
                                    textDecoration: 'none',
                                    padding: '0.5rem 1.25rem',
                                    background: 'rgba(59,130,246,0.55)',
                                    border: '1px solid rgba(255,255,255,0.20)',
                                    color: '#fff',
                                    borderRadius: '8px',
                                    fontWeight: 500
                                }}>
                                    Supply Chain Login
                                </Link>
                            </div>
                        )}
                    </div>
                </div>
            </header>

            <main style={{ flex: 1, padding: '2rem 0' }}>
                <div className="container">
                    {children}
                </div>
            </main>

            <footer style={{ 
                marginTop: 'auto', 
                borderTop: '1px solid rgba(255, 255, 255, 0.05)',
                padding: '1.5rem 0',
                background: 'rgba(255,255,255,0.02)',
                backdropFilter: 'blur(16px)',
                WebkitBackdropFilter: 'blur(16px)',
                textAlign: 'center',
                color: 'rgba(255, 255, 255, 0.45)',
                fontSize: '0.85rem'
            }}>
                <div className="container" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '1rem' }}>
                    <div>
                        &copy; 2026 PharmaGuard. Blockchain-Based Pharmaceutical Provenance.
                        <span style={{ margin: '0 0.75rem', opacity: 0.5 }}>|</span>
                        <Link to="/privacy" style={{ color: 'inherit', textDecoration: 'none' }}>Privacy Policy</Link>
                        <span style={{ margin: '0 0.75rem', opacity: 0.5 }}>|</span>
                        <Link to="/terms" style={{ color: 'inherit', textDecoration: 'none' }}>Terms &amp; Conditions</Link>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <div style={{ width: '6px', height: '6px', borderRadius: '50%', backgroundColor: 'var(--success)', boxShadow: '0 0 8px var(--success)' }}></div>
                        Status: Operational
                    </div>
                </div>
            </footer>
        </div>
    );
};
