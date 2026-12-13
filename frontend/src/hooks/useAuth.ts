import { useContext } from 'react';
import { AuthContext } from '../context/AuthContext';
import { login as apiLogin, verify2fa as apiVerify2fa } from '../api/client';
import type { AuthUser } from '../types/auth';

export const getDefaultRouteForRole = (role: string): string => {
    switch (role) {
        case 'MANUFACTURER':
            return '/manufacturer/dashboard';
        case 'ADMIN':
            return '/admin';
        case 'AUTHORITY':
            return '/authority/reports';
        case 'CONSUMER':
            return '/consumer/history';
        case 'DISTRIBUTOR':
        case 'WHOLESALER':
        case 'PHARMACY':
            return '/dashboard';
        default:
            return '/dashboard';
    }
};

export const useAuth = () => {
    const context = useContext(AuthContext);

    if (context === undefined) {
        throw new Error('useAuth must be used within an AuthProvider');
    }

    const { user, setUser, logout } = context;

    const setSession = (authUser: AuthUser) => {
        setUser(authUser);
    };

    const requestSupplyChainOtp = async (username: string, password: string) => {
        return apiLogin(username, password);
    };

    const verifySupplyChainOtp = async (username: string, otp: string): Promise<AuthUser> => {
        const response = await apiVerify2fa(username, otp);
        if (!response || !response.username || !response.role || !response.token) {
            throw new Error('Incomplete authentication response from server.');
        }
        const authUser: AuthUser = {
            username: response.username,
            role: response.role,
            token: response.token
        };
        setSession(authUser);
        return authUser;
    };

    return { user, setSession, requestSupplyChainOtp, verifySupplyChainOtp, logout };
};
