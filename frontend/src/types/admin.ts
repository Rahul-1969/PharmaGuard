export interface UserResponse {
    id: number;
    username: string;
    role: string;
    enabled: boolean;
}

export interface UpdateUserStatusRequest {
    enabled: boolean;
}
