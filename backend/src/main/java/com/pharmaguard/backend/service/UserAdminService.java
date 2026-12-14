package com.pharmaguard.backend.service;

import com.pharmaguard.backend.dto.UserResponse;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class UserAdminService {

    private final UserRepository userRepository;

    public UserAdminService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream()
                .map(UserResponse::from)
                .collect(Collectors.toList());
    }

    public UserResponse updateUserStatus(Long id, boolean enabled) {
        return updateUserStatus(id, enabled, null);
    }

    public UserResponse updateUserStatus(Long id, boolean enabled, String actingUsername) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found with id: " + id));

        if (!enabled) {
            if (actingUsername != null && actingUsername.equalsIgnoreCase(user.getUsername())) {
                throw new IllegalArgumentException("Administrators cannot disable their own active account");
            }
            if (user.getRole() == Role.ADMIN && user.isEnabled()
                    && userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1) {
                throw new IllegalArgumentException("Cannot disable the last active ADMIN account");
            }
        }

        user.setEnabled(enabled);
        User savedUser = userRepository.save(user);

        return UserResponse.from(savedUser);
    }
}
