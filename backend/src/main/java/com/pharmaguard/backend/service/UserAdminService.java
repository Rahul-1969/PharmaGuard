package com.pharmaguard.backend.service;

import com.pharmaguard.backend.dto.UserResponse;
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
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found with id: " + id));
        
        user.setEnabled(enabled);
        User savedUser = userRepository.save(user);
        
        return UserResponse.from(savedUser);
    }
}
