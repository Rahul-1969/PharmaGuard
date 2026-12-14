import React, { useEffect, useState } from 'react';
import { getUsers, updateUserStatus } from '../../api/client';
import type { UserResponse } from '../../types/admin';

export const AdminUsers: React.FC = () => {
    const [users, setUsers] = useState<UserResponse[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    const fetchUsers = async () => {
        try {
            setLoading(true);
            const data = await getUsers();
            setUsers(data);
            setError(null);
        } catch (err: any) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        let active = true;
        getUsers()
            .then((data) => {
                if (active) {
                    setUsers(data);
                    setError(null);
                }
            })
            .catch((err: any) => {
                if (active) {
                    setError(err.message);
                }
            })
            .finally(() => {
                if (active) {
                    setLoading(false);
                }
            });
        return () => {
            active = false;
        };
    }, []);

    const handleToggleStatus = async (id: number, currentStatus: boolean) => {
        try {
            setError(null);
            await updateUserStatus(id, !currentStatus);
            fetchUsers();
        } catch (err: any) {
            setError('Failed to update user status: ' + (err?.message || 'Unknown error'));
        }
    };

    return (
        <div style={{ maxWidth: '1000px', margin: '0 auto' }}>
            <h1 style={{ marginBottom: '2rem' }}>User Management</h1>
            
            {error && <div style={{ color: 'red', marginBottom: '1rem' }}>{error}</div>}
            
            {loading ? (
                <div>Loading users...</div>
            ) : (
                <div style={{ background: 'var(--bg-secondary)', borderRadius: '8px', overflow: 'hidden', border: '1px solid var(--border-light)' }}>
                    <table style={{ width: '100%', borderCollapse: 'collapse' }}>
                        <thead style={{ background: 'var(--bg-tertiary)', borderBottom: '1px solid var(--border-light)' }}>
                            <tr>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>ID</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Username</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Role</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Status</th>
                                <th style={{ padding: '1rem', textAlign: 'left' }}>Actions</th>
                            </tr>
                        </thead>
                        <tbody>
                            {users.map((u) => (
                                <tr key={u.id} style={{ borderBottom: '1px solid var(--border-light)' }}>
                                    <td style={{ padding: '1rem' }}>{u.id}</td>
                                    <td style={{ padding: '1rem' }}>{u.username}</td>
                                    <td style={{ padding: '1rem' }}>{u.role}</td>
                                    <td style={{ padding: '1rem' }}>
                                        <span style={{
                                            padding: '0.25rem 0.5rem',
                                            borderRadius: '8px',
                                            fontSize: '0.85rem',
                                            fontWeight: 600,
                                            background: u.enabled ? '#dcfce7' : '#fee2e2',
                                            color: u.enabled ? '#166534' : '#991b1b'
                                        }}>
                                            {u.enabled ? 'ACTIVE' : 'DISABLED'}
                                        </span>
                                    </td>
                                    <td style={{ padding: '1rem' }}>
                                        <button 
                                            onClick={() => handleToggleStatus(u.id, u.enabled)}
                                            style={{ 
                                                padding: '0.25rem 0.5rem', 
                                                cursor: 'pointer', 
                                                background: u.enabled ? '#fee2e2' : '#dcfce7', 
                                                color: u.enabled ? '#991b1b' : '#166534', 
                                                border: '1px solid var(--border-light)', 
                                                borderRadius: '4px',
                                                fontWeight: 600
                                            }}
                                        >
                                            {u.enabled ? 'Disable' : 'Enable'}
                                        </button>
                                    </td>
                                </tr>
                            ))}
                            {users.length === 0 && (
                                <tr>
                                    <td colSpan={5} style={{ padding: '2rem', textAlign: 'center', color: 'var(--text-tertiary)' }}>
                                        No users found.
                                    </td>
                                </tr>
                            )}
                        </tbody>
                    </table>
                </div>
            )}
        </div>
    );
};
