package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.CreateAuthorityRequest;
import com.pharmaguard.backend.dto.UpdateUserStatusRequest;
import com.pharmaguard.backend.dto.UserResponse;
import com.pharmaguard.backend.exception.DuplicateOrganizationException;
import com.pharmaguard.backend.model.AccountType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.service.OtpService;
import com.pharmaguard.backend.service.UserAdminService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{3,50}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserAdminService userAdminService;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminController(UserAdminService userAdminService, UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this(userAdminService, userRepository, null, passwordEncoder);
    }

    @Autowired
    public AdminController(
            UserAdminService userAdminService,
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userAdminService = userAdminService;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserResponse>> listUsers() {
        requireEnabledAdminUsername();
        return ResponseEntity.ok(userAdminService.listUsers());
    }

    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> updateUserStatus(
            @PathVariable Long id,
            @RequestBody(required = false) UpdateUserStatusRequest request) {
        String actingUsername = requireEnabledAdminUsername();
        if (request == null) {
            throw new IllegalArgumentException("Status request body is required");
        }
        UserResponse updatedUser = userAdminService.updateUserStatus(id, request.isEnabled(), actingUsername);
        return ResponseEntity.ok(updatedUser);
    }

    @PostMapping("/authority")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> createAuthority(@Valid @RequestBody CreateAuthorityRequest request) {
        requireEnabledAdminUsername();
        String cleanUsername = request.getUsername().trim();
        String cleanEmail = OtpService.normalizeEmail(request.getEmail());

        if (!USERNAME_PATTERN.matcher(cleanUsername).matches()) {
            throw new IllegalArgumentException("Username must be 3-50 characters using letters, digits, ., _, or -");
        }
        if (cleanEmail == null || !EMAIL_PATTERN.matcher(cleanEmail).matches()) {
            throw new IllegalArgumentException("Please enter a valid email address");
        }
        if (userRepository.findByUsername(cleanUsername).isPresent()
                || userRepository.existsByUsernameIgnoreCase(cleanUsername)) {
            throw new DuplicateOrganizationException("Username is already in use");
        }
        if (userRepository.existsByEmailIgnoreCase(cleanEmail)
                || userRepository.findByEmail(cleanEmail).isPresent()) {
            throw new DuplicateOrganizationException("Email is already in use");
        }
        if (organizationRepository != null && organizationRepository.existsByNormalizedOrgName(cleanUsername)) {
            throw new DuplicateOrganizationException("Username conflicts with an existing registered organization");
        }

        User user = new User();
        user.setUsername(cleanUsername);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(cleanEmail);
        user.setRole(Role.AUTHORITY);
        user.setAccountType(AccountType.SUPPLY_CHAIN);
        user.setEnabled(true);
        userRepository.save(user);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    private String requireEnabledAdminUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new AccessDeniedException("Authentication required");
        }
        if (userRepository != null) {
            userRepository.findByUsername(auth.getName()).ifPresent(admin -> {
                if (!admin.isEnabled()) {
                    throw new AccessDeniedException("User account is disabled");
                }
            });
        }
        return auth.getName();
    }
}
