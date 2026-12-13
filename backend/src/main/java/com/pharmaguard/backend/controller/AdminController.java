package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.CreateAuthorityRequest;
import com.pharmaguard.backend.dto.UpdateUserStatusRequest;
import com.pharmaguard.backend.dto.UserResponse;
import com.pharmaguard.backend.model.AccountType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.service.UserAdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserAdminService userAdminService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminController(UserAdminService userAdminService, UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userAdminService = userAdminService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserResponse>> listUsers() {
        return ResponseEntity.ok(userAdminService.listUsers());
    }

    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> updateUserStatus(
            @PathVariable Long id,
            @RequestBody UpdateUserStatusRequest request) {
        UserResponse updatedUser = userAdminService.updateUserStatus(id, request.isEnabled());
        return ResponseEntity.ok(updatedUser);
    }

    @PostMapping("/authority")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> createAuthority(@RequestBody CreateAuthorityRequest request) {
        if (userRepository.findByUsername(request.getUsername()).isPresent()) {
            return ResponseEntity.badRequest().build();
        }
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(request.getEmail());
        user.setRole(Role.AUTHORITY);
        user.setAccountType(AccountType.SUPPLY_CHAIN);
        user.setEnabled(true);
        userRepository.save(user);
        return ResponseEntity.ok(UserResponse.from(user));
    }
}
