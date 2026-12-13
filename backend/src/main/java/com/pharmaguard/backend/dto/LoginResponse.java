package com.pharmaguard.backend.dto;

import com.pharmaguard.backend.model.Role;

public class LoginResponse {
    private Long id;
    private String username;
    private Role role;
    private String token;

    public LoginResponse(Long id, String username, Role role, String token) {
        this.id = id;
        this.username = username;
        this.role = role;
        this.token = token;
    }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}
