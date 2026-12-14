package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.RegisterOrganizationRequest;
import com.pharmaguard.backend.dto.RegisterOrganizationResponse;
import com.pharmaguard.backend.exception.DuplicateOrganizationException;
import com.pharmaguard.backend.exception.InvalidCredentialsException;
import com.pharmaguard.backend.model.AccountType;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.OrganizationType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.service.OtpService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/public/auth")
public class OrganizationRegistrationController {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{3,50}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern CONTROL_OR_NON_SPACE_WHITESPACE = Pattern.compile("[\\u0000-\\u001F\\u007F]|(?:\\p{Z}(?<! ))");

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;

    public OrganizationRegistrationController(UserRepository userRepository, OrganizationRepository organizationRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/register-organization")
    @Transactional
    public ResponseEntity<RegisterOrganizationResponse> registerOrganization(@Valid @RequestBody RegisterOrganizationRequest request) {
        String rawOrgName = request.getOrgName();
        if (CONTROL_OR_NON_SPACE_WHITESPACE.matcher(rawOrgName).find()) {
            throw new IllegalArgumentException("Organization name must not contain control characters, tabs, non-ASCII spaces, or line breaks");
        }
        String cleanUsername = request.getUsername().trim();
        String cleanEmail = OtpService.normalizeEmail(request.getEmail());
        String cleanOrgName = trimAsciiSpaces(rawOrgName);

        if (cleanUsername.isEmpty() || cleanEmail.isEmpty() || cleanOrgName.isEmpty()) {
            throw new IllegalArgumentException("Username, email, and organization name must not be blank");
        }
        if (!USERNAME_PATTERN.matcher(cleanUsername).matches()) {
            throw new IllegalArgumentException("Username must be 3-50 characters using letters, digits, ., _, or -");
        }
        if (!EMAIL_PATTERN.matcher(cleanEmail).matches()) {
            throw new IllegalArgumentException("Please enter a valid email address");
        }

        if (userRepository.findByUsername(cleanUsername).isPresent()
                || userRepository.existsByUsernameIgnoreCase(cleanUsername)) {
            throw new InvalidCredentialsException("Username is already in use");
        }
        if (userRepository.findByEmailIgnoreCase(cleanEmail).isPresent()
                || userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new InvalidCredentialsException("Email is already in use");
        }
        if (organizationRepository.existsByNormalizedOrgName(cleanOrgName)) {
            throw new DuplicateOrganizationException("An organization with this name is already registered");
        }
        if (organizationRepository.existsByNormalizedOrgName(cleanUsername)
                || userRepository.existsByUsernameIgnoreCase(cleanOrgName)) {
            throw new DuplicateOrganizationException(
                    "Organization name or username conflicts with an existing registered identity"
            );
        }

        Role role = request.getRole();
        if (role != Role.MANUFACTURER && role != Role.DISTRIBUTOR && role != Role.WHOLESALER && role != Role.PHARMACY) {
            throw new InvalidCredentialsException("Invalid role for supply-chain registration");
        }
        if (!role.name().equals(request.getOrgType().name())) {
            throw new IllegalArgumentException("Organization type must match registered supply-chain role");
        }

        User user = new User();
        user.setUsername(cleanUsername);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(cleanEmail);
        user.setRole(role);
        user.setAccountType(AccountType.SUPPLY_CHAIN);
        user.setEnabled(true);
        userRepository.save(user);

        Organization org = new Organization();
        org.setOrgName(cleanOrgName);
        org.setOrgType(request.getOrgType());
        org.setOwningUser(user);
        org.setApprovalStatus(OrganizationStatus.PENDING_APPROVAL);
        organizationRepository.save(org);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new RegisterOrganizationResponse(user.getUsername(), org.getOrgName(), org.getApprovalStatus()));
    }

    /**
     * Strips leading/trailing ASCII spaces (0x20) to match PostgreSQL BTRIM(org_name)
     * and JPQL TRIM(o.orgName) semantics identically.
     */
    private static String trimAsciiSpaces(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == ' ') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == ' ') {
            end--;
        }
        return value.substring(start, end);
    }
}
