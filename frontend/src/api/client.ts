
import type { LoginOtpRequiredResponse, LoginResponse } from '../types/auth';
import type { CreatePackageRequest, PackageData, TransferPackageRequest, VerificationResult } from '../types/package';
import type { ReportResponse } from '../types/report';
import type { UserResponse, UpdateUserStatusRequest } from '../types/admin';
import type { ConsumerAuthResponse } from '../types/consumerAuth';
import type { ConsumerScanHistory } from '../types/scanHistory';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '';

export const isTokenExpired = (token: string): boolean => {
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

const notifyUnauthorizedSession = () => {
    sessionStorage.removeItem('authUser');
    window.dispatchEvent(new CustomEvent('pharmaguard:unauthorized'));
};

const getAuthToken = (): string | null => {
    const stored = sessionStorage.getItem('authUser');
    if (!stored) {
        return null;
    }
    try {
        const user = JSON.parse(stored);
        if (!user || typeof user.token !== 'string' || !user.token) {
            return null;
        }
        if (isTokenExpired(user.token)) {
            notifyUnauthorizedSession();
            return null;
        }
        return user.token;
    } catch {
        notifyUnauthorizedSession();
        return null;
    }
};

const fetchWithAuth = async (endpoint: string, options: RequestInit = {}) => {
    const token = getAuthToken();
    const headers = new Headers(options.headers || {});

    if (token) {
        headers.set('Authorization', `Bearer ${token}`);
    }

    const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        ...options,
        headers,
    });

    if (response.status === 401 && token) {
        notifyUnauthorizedSession();
    }

    return response;
};

interface ApiError extends Error {
    status?: number;
}

const buildApiError = async (response: Response, fallbackMessage: string): Promise<ApiError> => {
    const text = await response.text();
    let message = fallbackMessage;
    if (text) {
        try {
            const json = JSON.parse(text);
            message = json.details || json.error || json.message || text;
        } catch {
            message = text;
        }
    }
    const error: ApiError = new Error(message);
    error.status = response.status;
    return error;
};

export const fetchHealthStatus = async () => {
    const response = await fetch(`${API_BASE_URL}/actuator/health`);
    if (!response.ok) {
        throw await buildApiError(response, `Health check failed (${response.status})`);
    }
    return await response.json();
};

export const login = async (username: string, password: string): Promise<LoginOtpRequiredResponse> => {
    const response = await fetch(`${API_BASE_URL}/api/auth/login`, {
        method: 'POST',
        headers: {
            'Content-Type': 'application/json',
        },
        body: JSON.stringify({ username, password }),
    });

    if (!response.ok) {
        throw await buildApiError(response, 'Login failed');
    }

    return await response.json();
};

export const verify2fa = async (username: string, otp: string): Promise<LoginResponse> => {
    const response = await fetch(`${API_BASE_URL}/api/auth/verify-2fa`, {
        method: 'POST',
        headers: {
            'Content-Type': 'application/json',
        },
        body: JSON.stringify({ username, otp }),
    });

    if (!response.ok) {
        throw await buildApiError(response, `Verification failed (${response.status})`);
    }

    return await response.json();
};

const handleChaincodeResponse = async (response: Response) => {
    if (!response.ok) {
        throw await buildApiError(response, `API Error (${response.status})`);
    }
    const text = await response.text();
    try {
        return JSON.parse(text);
    } catch {
        return text;
    }
};

export const createPackage = async (request: CreatePackageRequest) => {
    const response = await fetchWithAuth('/api/chaincode/test-create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request)
    });
    return handleChaincodeResponse(response);
};

export const transferPackage = async (packageId: string, request: TransferPackageRequest) => {
    const response = await fetchWithAuth(`/api/chaincode/test-transfer/${encodeURIComponent(packageId)}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request)
    });
    return handleChaincodeResponse(response);
};

export const updatePackageState = async (packageId: string, newState: string) => {
    const response = await fetchWithAuth(`/api/chaincode/test-update/${encodeURIComponent(packageId)}?newState=${encodeURIComponent(newState)}`, {
        method: 'POST'
    });
    return handleChaincodeResponse(response);
};

export const queryPackage = async (packageId: string): Promise<PackageData> => {
    const response = await fetchWithAuth(`/api/chaincode/test-query/${encodeURIComponent(packageId)}`);
    return handleChaincodeResponse(response);
};

export const verifyPackage = async (packageId: string, verifyingParty: string): Promise<VerificationResult> => {
    const response = await fetchWithAuth(`/api/chaincode/test-verify/${encodeURIComponent(packageId)}?verifyingParty=${encodeURIComponent(verifyingParty)}`);
    return handleChaincodeResponse(response);
};

export const publicVerifyPackage = async (packageId: string, verifyingParty?: string): Promise<VerificationResult> => {
    const partyParam = verifyingParty ? `?verifyingParty=${encodeURIComponent(verifyingParty)}` : '';
    const response = await fetch(`${API_BASE_URL}/api/public/verify/${encodeURIComponent(packageId)}${partyParam}`);
    if (!response.ok) {
        throw await buildApiError(response, `Verification failed (${response.status})`);
    }
    return response.json();
};

export const submitReport = async (formData: FormData): Promise<ReportResponse> => {
    const response = await fetch(`${API_BASE_URL}/api/public/reports`, {
        method: 'POST',
        body: formData,
    });

    if (!response.ok) {
        throw await buildApiError(response, `Report submission failed (${response.status})`);
    }

    return response.json();
};

export const getUsers = async (): Promise<UserResponse[]> => {
    const response = await fetchWithAuth('/api/admin/users');
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch users (${response.status})`);
    }
    return response.json();
};

export const updateUserStatus = async (id: number, enabled: boolean): Promise<UserResponse> => {
    const request: UpdateUserStatusRequest = { enabled };
    const response = await fetchWithAuth(`/api/admin/users/${encodeURIComponent(String(id))}/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request)
    });
    if (!response.ok) {
        throw await buildApiError(response, `Failed to update user status (${response.status})`);
    }
    return response.json();
};

export const getAdminReports = async (status?: string, packageId?: string): Promise<ReportResponse[]> => {
    const query = new URLSearchParams();
    if (status) query.append('status', status);
    if (packageId) query.append('packageId', packageId);

    const url = `/api/admin/reports${query.toString() ? '?' + query.toString() : ''}`;
    const response = await fetchWithAuth(url);
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch reports (${response.status})`);
    }
    return response.json();
};

export const updateAdminReportStatus = async (id: number, status: string, reviewNotes?: string): Promise<ReportResponse> => {
    const response = await fetchWithAuth(`/api/admin/reports/${encodeURIComponent(String(id))}/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ status, reviewNotes })
    });
    if (!response.ok) {
        throw await buildApiError(response, `Failed to update report status (${response.status})`);
    }
    return response.json();
};

export const getAdminReportPhoto = async (id: number): Promise<Blob> => {
    const response = await fetchWithAuth(`/api/admin/reports/${encodeURIComponent(String(id))}/photo`);
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch report photo (${response.status})`);
    }
    return response.blob();
};

export const requestConsumerOtp = async (email: string) => {
    const response = await fetch(`${API_BASE_URL}/api/public/auth/consumer/request-otp`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email })
    });
    if (!response.ok) {
        throw await buildApiError(response, `Failed to request OTP (${response.status})`);
    }
    return response.json();
};

export const verifyConsumerOtp = async (email: string, otp: string): Promise<ConsumerAuthResponse> => {
    const response = await fetch(`${API_BASE_URL}/api/public/auth/consumer/verify-otp`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email, otp })
    });
    if (!response.ok) {
        throw await buildApiError(response, `Failed to verify OTP (${response.status})`);
    }
    return response.json();
};

export const consumerVerifyPackage = async (packageId: string): Promise<VerificationResult> => {
    const response = await fetchWithAuth(`/api/consumer/verify/${encodeURIComponent(packageId)}`);
    return handleChaincodeResponse(response);
};

export const getScanHistory = async (): Promise<ConsumerScanHistory[]> => {
    const response = await fetchWithAuth('/api/consumer/scan-history');
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch scan history (${response.status})`);
    }
    return response.json();
};

export const getManufacturerOrganization = async (): Promise<{ orgName: string }> => {
    const response = await fetchWithAuth('/api/manufacturer/organization');
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch organization (${response.status})`);
    }
    return response.json();
};

export const getManufacturerPackages = async () => {
    const response = await fetchWithAuth('/api/manufacturer/packages');
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch packages (${response.status})`);
    }
    return response.json();
};

export const getManufacturerPackageDetail = async (packageId: string) => {
    const response = await fetchWithAuth(`/api/manufacturer/packages/${encodeURIComponent(packageId)}`);
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch package detail (${response.status})`);
    }
    return response.json();
};

export const getManufacturerReports = async () => {
    const response = await fetchWithAuth('/api/manufacturer/reports');
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch reports (${response.status})`);
    }
    return response.json();
};

export const getAuthorityReports = async (): Promise<ReportResponse[]> => {
    const response = await fetchWithAuth('/api/authority/reports');
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch escalated reports (${response.status})`);
    }
    return response.json();
};

export const updateAuthorityReportNotes = async (id: number, reviewNotes: string): Promise<ReportResponse> => {
    const response = await fetchWithAuth(`/api/authority/reports/${encodeURIComponent(String(id))}/notes`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reviewNotes })
    });
    if (!response.ok) {
        throw await buildApiError(response, `Failed to update notes (${response.status})`);
    }
    return response.json();
};

export const authorityRecallPackage = async (packageId: string) => {
    const response = await fetchWithAuth(`/api/authority/packages/${encodeURIComponent(packageId)}/recall`, {
        method: 'POST'
    });
    return handleChaincodeResponse(response);
};

export const authorityBlockPackage = async (packageId: string) => {
    const response = await fetchWithAuth(`/api/authority/packages/${encodeURIComponent(packageId)}/block`, {
        method: 'POST'
    });
    return handleChaincodeResponse(response);
};

export const createAuthorityAccount = async (username: string, password: string, email: string) => {
    const response = await fetchWithAuth('/api/admin/authority', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password, email })
    });
    if (!response.ok) {
        throw await buildApiError(response, `Failed to create authority account (${response.status})`);
    }
    return response.json();
};
