import { createContext, useState } from 'react';
import type { ReactNode } from 'react';
import type { AuthUser } from '../types/auth';

interface AuthContextType {
    user: AuthUser | null;
    setUser: (user: AuthUser | null) => void;
    logout: () => void;
}

export const AuthContext = createContext<AuthContextType | undefined>(undefined);

const VALID_ROLES = new Set([
    'MANUFACTURER',
    'DISTRIBUTOR',
    'WHOLESALER',
    'PHARMACY',
    'CONSUMER',
    'ADMIN',
    'AUTHORITY'
]);

const isJwtLike = (value: string): boolean => {
    return /^[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}$/.test(value);
};

const isTokenExpired = (token: string): boolean => {
    try {
        const parts = token.split('.');
        if (parts.length !== 3) return true;
        const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
        const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
        const payload = JSON.parse(atob(padded));
        if (!payload || typeof payload !== 'object' || typeof payload.exp !== 'number') {
            return true;
        }
        return payload.exp * 1000 <= Date.now();
    } catch {
        return true;
    }
};

const parseValidAuthUser = (candidate: unknown): AuthUser | null => {
    if (!candidate || typeof candidate !== 'object') return null;
    const raw = candidate as Record<string, unknown>;
    if (
        typeof raw.username === 'string' && raw.username.trim().length > 0 &&
        !isJwtLike(raw.username.trim()) &&
        typeof raw.role === 'string' && VALID_ROLES.has(raw.role) &&
        typeof raw.token === 'string' && raw.token.length > 0 &&
        !isTokenExpired(raw.token)
    ) {
        return { username: raw.username.trim(), role: raw.role, token: raw.token };
    }
    return null;
};

const readStoredAuthUser = (): AuthUser | null => {
    const storedUser = sessionStorage.getItem('authUser');
    if (!storedUser) return null;
    try {
        const valid = parseValidAuthUser(JSON.parse(storedUser));
        if (valid) {
            return valid;
        }
    } catch (e) {
        console.error('Failed to parse stored user', e);
    }
    sessionStorage.removeItem('authUser');
    return null;
};

export const AuthProvider = ({ children }: { children: ReactNode }) => {
    const [user, setUserState] = useState<AuthUser | null>(() => readStoredAuthUser());

    const setUser = (newUser: AuthUser | null) => {
        if (newUser === null) {
            setUserState(null);
            sessionStorage.removeItem('authUser');
            return;
        }
        const valid = parseValidAuthUser(newUser);
        if (!valid) {
            setUserState(null);
            sessionStorage.removeItem('authUser');
            throw new Error('Invalid authentication session received from server.');
        }
        setUserState(valid);
        sessionStorage.setItem('authUser', JSON.stringify(valid));
    };

    const logout = () => {
        setUser(null);
    };

    return (
        <AuthContext.Provider value={{ user, setUser, logout }}>
            {children}
        </AuthContext.Provider>
    );
};
