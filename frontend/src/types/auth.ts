export interface LoginResponse {
    id: number;
    username: string;
    role: string;
    token: string;
}

export interface LoginOtpRequiredResponse {
    otpRequired: boolean;
    message: string;
}

export interface AuthUser {
    username: string;
    role: string;
    token: string;
}
