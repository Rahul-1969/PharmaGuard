
import type { LoginOtpRequiredResponse, LoginResponse } from '../types/auth';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '';

const getAuthToken = () => {
    const stored = sessionStorage.getItem('authUser');
    if (stored) {
        try {
            const user = JSON.parse(stored);
            return user.token;
        } catch (e) {
            return null;
        }
    }
    return null;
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
    try {
        const response = await fetchWithAuth('/actuator/health');
        if (!response.ok) {
            throw new Error(`HTTP error! status: ${response.status}`);
        }
        return await response.json();
    } catch (error) {
        console.error("Could not fetch health status:", error);
        throw error;
    }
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

import type { CreatePackageRequest, TransferPackageRequest } from '../types/package';

const handleChaincodeResponse = async (response: Response) => {
    const text = await response.text();
    if (!response.ok) {
        throw new Error(text || `API Error: ${response.status}`);
    }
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
    const response = await fetchWithAuth(`/api/chaincode/test-transfer/${packageId}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request)
    });
    return handleChaincodeResponse(response);
};

export const updatePackageState = async (packageId: string, newState: string) => {
    const response = await fetchWithAuth(`/api/chaincode/test-update/${packageId}?newState=${encodeURIComponent(newState)}`, {
        method: 'POST'
    });
    return handleChaincodeResponse(response);
};

export const queryPackage = async (packageId: string) => {
    const response = await fetchWithAuth(`/api/chaincode/test-query/${packageId}`);
    return handleChaincodeResponse(response);
};

export const verifyPackage = async (packageId: string, verifyingParty: string) => {
    const response = await fetchWithAuth(`/api/chaincode/test-verify/${packageId}?verifyingParty=${encodeURIComponent(verifyingParty)}`);
    return handleChaincodeResponse(response);
};

import type { ReportResponse } from '../types/report';

/**
 * Submit an anonymous consumer report as multipart/form-data.
 * No auth header is attached — this hits the public /api/public/reports endpoint.
 * The caller is responsible for building the FormData with:
 *   packageId (required), reason (required), description?, reporterContact?, photo?
 */
export const submitReport = async (formData: FormData): Promise<ReportResponse> => {
    // Use plain fetch (no auth headers) — endpoint is public.
    const response = await fetch(`${API_BASE_URL}/api/public/reports`, {
        method: 'POST',
        body: formData,
        // Do NOT set Content-Type manually — browser sets it with the correct boundary for multipart.
    });

    const text = await response.text();

    if (!response.ok) {
        // Attach HTTP status to error so the UI can detect 429 separately.
        const err: any = new Error(text || `Report submission failed (HTTP ${response.status})`);
        err.status = response.status;
        // Try to parse JSON error body for a cleaner message.
        try {
            const json = JSON.parse(text);
            err.message = json.details || json.error || text;
        } catch {
            /* keep the raw text message */
        }
        throw err;
    }

    return JSON.parse(text) as ReportResponse;
};

import type { UserResponse, UpdateUserStatusRequest } from '../types/admin';

export const getUsers = async (): Promise<UserResponse[]> => {
    const response = await fetchWithAuth('/api/admin/users');
    if (!response.ok) {
        throw new Error(`Failed to fetch users: ${response.status}`);
    }
    return response.json();
};

export const updateUserStatus = async (id: number, enabled: boolean): Promise<UserResponse> => {
    const request: UpdateUserStatusRequest = { enabled };
    const response = await fetchWithAuth(`/api/admin/users/${id}/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request)
    });
    if (!response.ok) {
        throw new Error(`Failed to update user status: ${response.status}`);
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
        throw new Error(`Failed to fetch reports: ${response.status}`);
    }
    return response.json();
};

export const updateAdminReportStatus = async (id: number, status: string, reviewNotes?: string): Promise<ReportResponse> => {
    const response = await fetchWithAuth(`/api/admin/reports/${id}/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ status, reviewNotes })
    });
    if (!response.ok) {
        throw await buildApiError(response, `Failed to update report status: ${response.status}`);
    }
    return response.json();
};

export const getAdminReportPhoto = async (id: number): Promise<Blob> => {
    const response = await fetchWithAuth(`/api/admin/reports/${id}/photo`);
    if (!response.ok) {
        throw await buildApiError(response, `Failed to fetch report photo (${response.status})`);
    }
    return response.blob();
};

import type { ConsumerAuthResponse } from '../types/consumerAuth';
import type { ConsumerScanHistory } from '../types/scanHistory';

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

export const consumerVerifyPackage = async (packageId: string) => {
    const response = await fetchWithAuth(`/api/consumer/verify/${encodeURIComponent(packageId)}`);
    return handleChaincodeResponse(response);
};

export const getScanHistory = async (): Promise<ConsumerScanHistory[]> => {
    const response = await fetchWithAuth('/api/consumer/scan-history');
    if (!response.ok) {
        throw new Error(`Failed to fetch scan history: ${response.status}`);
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
    if (!response.ok) throw new Error(`Failed to fetch packages: ${response.status}`);
    return response.json();
};

export const getManufacturerPackageDetail = async (packageId: string) => {
    const response = await fetchWithAuth(`/api/manufacturer/packages/${encodeURIComponent(packageId)}`);
    if (!response.ok) throw new Error(`Failed to fetch package detail: ${response.status}`);
    return response.json();
};

export const getManufacturerReports = async () => {
    const response = await fetchWithAuth('/api/manufacturer/reports');
    if (!response.ok) throw new Error(`Failed to fetch reports: ${response.status}`);
    return response.json();
};

export const getAuthorityReports = async () => {
    const response = await fetchWithAuth('/api/authority/reports');
    if (!response.ok) throw new Error(`Failed to fetch escalated reports: ${response.status}`);
    return response.json();
};

export const updateAuthorityReportNotes = async (id: number, reviewNotes: string) => {
    const response = await fetchWithAuth(`/api/authority/reports/${id}/notes`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reviewNotes })
    });
    if (!response.ok) throw await buildApiError(response, `Failed to update notes: ${response.status}`);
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
    if (!response.ok) throw new Error(`Failed to create authority account: ${response.status}`);
    return response.json();
};
