package com.pharmaguard.backend.service;

import com.pharmaguard.backend.dto.LoginRequest;
import com.pharmaguard.backend.dto.LoginResponse;
import com.pharmaguard.backend.dto.Verify2faRequest;
import com.pharmaguard.backend.exception.InvalidCredentialsException;
import com.pharmaguard.backend.model.AccountType;
import com.pharmaguard.backend.model.OtpPurpose;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.security.JwtTokenProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final OtpService otpService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider, OtpService otpService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.otpService = otpService;
    }

    public void authenticateAndSendOtp(LoginRequest request) {
        String username = request.getUsername() != null ? request.getUsername().trim() : "";
        Optional<User> userOpt = userRepository.findByUsername(username);

        if (userOpt.isEmpty() || !userOpt.get().isEnabled()) {
            throw new InvalidCredentialsException("Invalid username or password");
        }

        User user = userOpt.get();
        if (user.getAccountType() != AccountType.SUPPLY_CHAIN || user.getPassword() == null) {
            throw new InvalidCredentialsException("Invalid username or password");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new InvalidCredentialsException("Invalid username or password");
        }

        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new InvalidCredentialsException("No email on file for this account");
        }

        otpService.generateAndSendOtp(OtpService.normalizeEmail(user.getEmail()), OtpPurpose.SUPPLY_CHAIN_2FA);
    }

    public LoginResponse completeLogin(Verify2faRequest request) {
        String username = request.getUsername() != null ? request.getUsername().trim() : "";
        Optional<User> userOpt = userRepository.findByUsername(username);

        if (userOpt.isEmpty() || !userOpt.get().isEnabled()) {
            throw new InvalidCredentialsException("Invalid username or password");
        }

        User user = userOpt.get();
        if (user.getAccountType() != AccountType.SUPPLY_CHAIN
                || user.getEmail() == null
                || user.getEmail().isBlank()) {
            throw new InvalidCredentialsException("Invalid username or password");
        }

        otpService.verifyOtp(OtpService.normalizeEmail(user.getEmail()), OtpPurpose.SUPPLY_CHAIN_2FA, request.getOtp());

        String token = jwtTokenProvider.generateToken(user.getUsername(), user.getRole());

        return new LoginResponse(user.getId(), user.getUsername(), user.getRole(), token);
    }
}
