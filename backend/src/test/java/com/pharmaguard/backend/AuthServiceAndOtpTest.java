package com.pharmaguard.backend;

import com.pharmaguard.backend.controller.ConsumerAuthController;
import com.pharmaguard.backend.dto.LoginRequest;
import com.pharmaguard.backend.dto.LoginResponse;
import com.pharmaguard.backend.dto.Verify2faRequest;
import com.pharmaguard.backend.exception.InvalidCredentialsException;
import com.pharmaguard.backend.exception.InvalidOtpException;
import com.pharmaguard.backend.exception.OtpRateLimitExceededException;
import com.pharmaguard.backend.model.AccountType;
import com.pharmaguard.backend.model.OtpCode;
import com.pharmaguard.backend.model.OtpPurpose;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.OtpCodeRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.security.JwtTokenProvider;
import com.pharmaguard.backend.service.AuthService;
import com.pharmaguard.backend.service.EmailService;
import com.pharmaguard.backend.service.OtpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.crypto.KeyGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceAndOtpTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private OtpCodeRepository otpCodeRepository;

    @Mock
    private EmailService emailService;

    private PasswordEncoder passwordEncoder;
    private JwtTokenProvider jwtTokenProvider;
    private OtpService otpService;
    private AuthService authService;
    private ConsumerAuthController consumerAuthController;

    @BeforeEach
    void setUp() throws NoSuchAlgorithmException {
        passwordEncoder = new BCryptPasswordEncoder();
        KeyGenerator keyGen = KeyGenerator.getInstance("HmacSHA256");
        keyGen.init(256);
        String ephemeralSecret = Base64.getEncoder().encodeToString(keyGen.generateKey().getEncoded());
        jwtTokenProvider = new JwtTokenProvider(ephemeralSecret, 3600000L);
        otpService = new OtpService(otpCodeRepository, emailService, passwordEncoder);
        authService = new AuthService(userRepository, passwordEncoder, jwtTokenProvider, otpService);
        consumerAuthController = new ConsumerAuthController(otpService, userRepository, jwtTokenProvider);
    }

    private User makeSupplyChainUser(String username, String email, Role role, boolean enabled) {
        User u = new User();
        u.setId(10L);
        u.setUsername(username);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("TestPass!123"));
        u.setRole(role);
        u.setAccountType(AccountType.SUPPLY_CHAIN);
        u.setEnabled(enabled);
        return u;
    }

    @Test
    void supplyChainLogin_validCredentials_sendsSixDigitOtpWithoutIssuingJwt() {
        User user = makeSupplyChainUser("test_manufacturer", "mfg@example.com", Role.MANUFACTURER, true);
        when(userRepository.findByUsername("test_manufacturer")).thenReturn(Optional.of(user));
        when(otpCodeRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(eq("mfg@example.com"), eq(OtpPurpose.SUPPLY_CHAIN_2FA), any()))
                .thenReturn(0);

        LoginRequest req = new LoginRequest();
        req.setUsername("test_manufacturer");
        req.setPassword("TestPass!123");
        authService.authenticateAndSendOtp(req);

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtp(eq("mfg@example.com"), otpCaptor.capture());
        String sentOtp = otpCaptor.getValue();
        assertTrue(sentOtp.matches("^\\d{6}$"));

        ArgumentCaptor<OtpCode> savedCaptor = ArgumentCaptor.forClass(OtpCode.class);
        verify(otpCodeRepository).save(savedCaptor.capture());
        assertNotEquals(sentOtp, savedCaptor.getValue().getOtpHash());
        assertTrue(passwordEncoder.matches(sentOtp, savedCaptor.getValue().getOtpHash()));
    }

    @Test
    void supplyChainLogin_invalidPassword_rejectedWithoutSendingOtp() {
        User user = makeSupplyChainUser("test_manufacturer", "mfg@example.com", Role.MANUFACTURER, true);
        when(userRepository.findByUsername("test_manufacturer")).thenReturn(Optional.of(user));

        LoginRequest req = new LoginRequest();
        req.setUsername("test_manufacturer");
        req.setPassword("WrongPass!");

        assertThrows(InvalidCredentialsException.class, () -> authService.authenticateAndSendOtp(req));
        verifyNoInteractions(emailService);
    }

    @Test
    void supplyChainLogin_disabledAccount_rejectedOnBothSteps() {
        User disabled = makeSupplyChainUser("disabled_mfg", "disabled@example.com", Role.MANUFACTURER, false);
        when(userRepository.findByUsername("disabled_mfg")).thenReturn(Optional.of(disabled));

        LoginRequest loginReq = new LoginRequest();
        loginReq.setUsername("disabled_mfg");
        loginReq.setPassword("TestPass!123");
        assertThrows(InvalidCredentialsException.class, () -> authService.authenticateAndSendOtp(loginReq));

        Verify2faRequest otpReq = new Verify2faRequest();
        otpReq.setUsername("disabled_mfg");
        otpReq.setOtp("123456");
        assertThrows(InvalidCredentialsException.class, () -> authService.completeLogin(otpReq));
        verifyNoInteractions(otpCodeRepository);
    }

    @Test
    void supplyChainVerify2fa_correctOtp_returnsJwtAndConsumesCode() {
        User user = makeSupplyChainUser("test_authority", "auth@example.com", Role.AUTHORITY, true);
        when(userRepository.findByUsername("test_authority")).thenReturn(Optional.of(user));
        when(otpCodeRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(eq("auth@example.com"), eq(OtpPurpose.SUPPLY_CHAIN_2FA), any()))
                .thenReturn(0);

        AtomicReference<OtpCode> storedOtp = new AtomicReference<>();
        when(otpCodeRepository.save(any(OtpCode.class))).thenAnswer(inv -> {
            OtpCode c = inv.getArgument(0);
            storedOtp.set(c);
            return c;
        });

        LoginRequest loginReq = new LoginRequest();
        loginReq.setUsername("test_authority");
        loginReq.setPassword("TestPass!123");
        authService.authenticateAndSendOtp(loginReq);

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtp(eq("auth@example.com"), otpCaptor.capture());

        when(otpCodeRepository.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                eq("auth@example.com"), eq(OtpPurpose.SUPPLY_CHAIN_2FA), any()))
                .thenReturn(Optional.of(storedOtp.get()));

        Verify2faRequest verifyReq = new Verify2faRequest();
        verifyReq.setUsername("test_authority");
        verifyReq.setOtp(otpCaptor.getValue());
        LoginResponse response = authService.completeLogin(verifyReq);

        assertEquals("test_authority", response.getUsername());
        assertEquals(Role.AUTHORITY, response.getRole());
        assertNotNull(response.getToken());
        assertTrue(jwtTokenProvider.validateToken(response.getToken()));
        assertEquals("test_authority", jwtTokenProvider.getUsernameFromToken(response.getToken()));
        assertEquals(Role.AUTHORITY, jwtTokenProvider.getRoleFromToken(response.getToken()));
        assertTrue(storedOtp.get().isConsumed());
    }

    @Test
    void verifyOtp_incorrectAndExpiredOtp_throwExpectedExceptions() {
        OtpCode code = new OtpCode();
        code.setEmail("user@example.com");
        code.setPurpose(OtpPurpose.SUPPLY_CHAIN_2FA);
        code.setOtpHash(passwordEncoder.encode("654321"));
        code.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        code.setAttemptCount(0);
        code.setConsumed(false);

        when(otpCodeRepository.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                eq("user@example.com"), eq(OtpPurpose.SUPPLY_CHAIN_2FA), any()))
                .thenReturn(Optional.of(code))
                .thenReturn(Optional.empty());

        InvalidOtpException wrongEx = assertThrows(InvalidOtpException.class,
                () -> otpService.verifyOtp("user@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, "000000"));
        assertEquals("Invalid OTP", wrongEx.getMessage());
        assertEquals(1, code.getAttemptCount());

        InvalidOtpException expiredEx = assertThrows(InvalidOtpException.class,
                () -> otpService.verifyOtp("user@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, "654321"));
        assertEquals("Invalid or expired OTP", expiredEx.getMessage());
    }

    @Test
    void generateOtp_rateLimitReached_throwsRateLimitException() {
        when(otpCodeRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(eq("spam@example.com"), eq(OtpPurpose.CONSUMER_LOGIN), any()))
                .thenReturn(3);

        assertThrows(OtpRateLimitExceededException.class,
                () -> otpService.generateAndSendOtp("spam@example.com", OtpPurpose.CONSUMER_LOGIN));
    }

    @Test
    void consumerLogin_newAndExistingAndSupplyChainRejection_behaveSafely() {
        when(userRepository.findByEmailIgnoreCase("newconsumer@example.com")).thenReturn(Optional.empty());
        when(otpCodeRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(eq("newconsumer@example.com"), eq(OtpPurpose.CONSUMER_LOGIN), any()))
                .thenReturn(0);
        AtomicReference<OtpCode> storedOtp = new AtomicReference<>();
        when(otpCodeRepository.save(any(OtpCode.class))).thenAnswer(inv -> {
            OtpCode c = inv.getArgument(0);
            storedOtp.set(c);
            return c;
        });

        ResponseEntity<Map<String, String>> reqRes = consumerAuthController.requestOtp(Map.of("email", "newconsumer@example.com"));
        assertEquals(200, reqRes.getStatusCode().value());

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtp(eq("newconsumer@example.com"), otpCaptor.capture());

        when(otpCodeRepository.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                eq("newconsumer@example.com"), eq(OtpPurpose.CONSUMER_LOGIN), any()))
                .thenReturn(Optional.of(storedOtp.get()));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ResponseEntity<Map<String, String>> verifyNewRes = consumerAuthController.verifyOtp(
                Map.of("email", "newconsumer@example.com", "otp", otpCaptor.getValue()));
        assertEquals(200, verifyNewRes.getStatusCode().value());
        assertEquals("CONSUMER", verifyNewRes.getBody().get("role"));
        assertEquals("newconsumer@example.com", verifyNewRes.getBody().get("email"));
        assertTrue(jwtTokenProvider.validateToken(verifyNewRes.getBody().get("token")));

        // Existing consumer login reuses user record
        User existingConsumer = new User();
        existingConsumer.setEmail("existing@example.com");
        existingConsumer.setUsername("existing@example.com");
        existingConsumer.setRole(Role.CONSUMER);
        existingConsumer.setAccountType(AccountType.CONSUMER);
        existingConsumer.setEnabled(true);

        OtpCode existingCode = new OtpCode();
        existingCode.setEmail("existing@example.com");
        existingCode.setPurpose(OtpPurpose.CONSUMER_LOGIN);
        existingCode.setOtpHash(passwordEncoder.encode("112233"));
        existingCode.setExpiresAt(LocalDateTime.now().plusMinutes(5));

        when(userRepository.findByEmailIgnoreCase("existing@example.com")).thenReturn(Optional.of(existingConsumer));
        when(otpCodeRepository.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                eq("existing@example.com"), eq(OtpPurpose.CONSUMER_LOGIN), any()))
                .thenReturn(Optional.of(existingCode));

        ResponseEntity<Map<String, String>> existingRes = consumerAuthController.verifyOtp(
                Map.of("email", "existing@example.com", "otp", "112233"));
        assertEquals(200, existingRes.getStatusCode().value());
        assertEquals("CONSUMER", existingRes.getBody().get("role"));

        // F1 check: supply-chain user cannot obtain consumer token even with valid OTP row
        User supplyChainUser = makeSupplyChainUser("test_manufacturer", "mfg@example.com", Role.MANUFACTURER, true);
        when(userRepository.findByEmailIgnoreCase("mfg@example.com")).thenReturn(Optional.of(supplyChainUser));
        ResponseEntity<Map<String, String>> enumRes = consumerAuthController.requestOtp(Map.of("email", "mfg@example.com"));
        assertEquals(200, enumRes.getStatusCode().value());
        verify(emailService, never()).sendOtp(eq("mfg@example.com"), any());
        assertThrows(InvalidOtpException.class, () ->
                consumerAuthController.verifyOtp(Map.of("email", "mfg@example.com", "otp", "123456")));
    }

    @Test
    void generateOtp_secondOtpInvalidatesEarlierOtpWithoutAffectingOtherUsersOrPurposes() {
        List<OtpCode> mfg2faActive = new ArrayList<>();
        List<OtpCode> consumerActive = new ArrayList<>();
        List<OtpCode> otherUserActive = new ArrayList<>();

        OtpCode otherConsumerOtp = new OtpCode();
        otherConsumerOtp.setEmail("mfg@example.com");
        otherConsumerOtp.setPurpose(OtpPurpose.CONSUMER_LOGIN);
        otherConsumerOtp.setOtpHash(passwordEncoder.encode("777777"));
        otherConsumerOtp.setExpiresAt(LocalDateTime.now().plusMinutes(9));
        consumerActive.add(otherConsumerOtp);

        OtpCode anotherUserOtp = new OtpCode();
        anotherUserOtp.setEmail("other@example.com");
        anotherUserOtp.setPurpose(OtpPurpose.SUPPLY_CHAIN_2FA);
        anotherUserOtp.setOtpHash(passwordEncoder.encode("888888"));
        anotherUserOtp.setExpiresAt(LocalDateTime.now().plusMinutes(9));
        otherUserActive.add(anotherUserOtp);

        when(otpCodeRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(eq("mfg@example.com"), eq(OtpPurpose.SUPPLY_CHAIN_2FA), any()))
                .thenAnswer(inv -> mfg2faActive.size());
        when(otpCodeRepository.findByEmailIgnoreCaseAndPurposeAndConsumedFalse("mfg@example.com", OtpPurpose.SUPPLY_CHAIN_2FA))
                .thenAnswer(inv -> mfg2faActive.stream().filter(c -> !c.isConsumed()).toList());
        when(otpCodeRepository.save(any(OtpCode.class))).thenAnswer(inv -> {
            OtpCode c = inv.getArgument(0);
            if (!c.isConsumed() && "mfg@example.com".equals(c.getEmail()) && c.getPurpose() == OtpPurpose.SUPPLY_CHAIN_2FA && !mfg2faActive.contains(c)) {
                mfg2faActive.add(c);
            }
            return c;
        });

        otpService.generateAndSendOtp("MFG@Example.com", OtpPurpose.SUPPLY_CHAIN_2FA);
        assertEquals(1, mfg2faActive.size());
        OtpCode firstOtp = mfg2faActive.get(0);
        assertFalse(firstOtp.isConsumed());

        otpService.generateAndSendOtp(" mfg@example.com ", OtpPurpose.SUPPLY_CHAIN_2FA);
        assertEquals(2, mfg2faActive.size());
        OtpCode secondOtp = mfg2faActive.get(1);

        assertTrue(firstOtp.isConsumed());
        assertFalse(secondOtp.isConsumed());
        assertFalse(otherConsumerOtp.isConsumed());
        assertFalse(anotherUserOtp.isConsumed());

        // Attempting verification after OTP #1 was invalidated returns empty active query and rejects
        when(otpCodeRepository.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                eq("mfg@example.com"), eq(OtpPurpose.SUPPLY_CHAIN_2FA), any()))
                .thenAnswer(inv -> mfg2faActive.stream()
                        .filter(c -> !c.isConsumed() && c.getExpiresAt().isAfter(LocalDateTime.now()))
                        .reduce((a, b) -> b));

        ArgumentCaptor<String> sentOtps = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendOtp(eq("mfg@example.com"), sentOtps.capture());
        String otp1Code = sentOtps.getAllValues().get(0);
        String otp2Code = sentOtps.getAllValues().get(1);

        // First OTP cannot be reused; second OTP works once and cannot be reused afterward
        assertThrows(InvalidOtpException.class, () ->
                otpService.verifyOtp("mfg@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, otp1Code));
        otpService.verifyOtp("mfg@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, otp2Code);
        assertTrue(secondOtp.isConsumed());
        assertThrows(InvalidOtpException.class, () ->
                otpService.verifyOtp("mfg@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, otp2Code));
    }

    @Test
    void generateOtp_smtpFailure_marksNewOtpUnusableWithoutLeavingActiveCode() {
        when(otpCodeRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(eq("smtpfail@example.com"), eq(OtpPurpose.CONSUMER_LOGIN), any()))
                .thenReturn(0);
        when(otpCodeRepository.findByEmailIgnoreCaseAndPurposeAndConsumedFalse("smtpfail@example.com", OtpPurpose.CONSUMER_LOGIN))
                .thenReturn(List.of());
        AtomicReference<OtpCode> created = new AtomicReference<>();
        when(otpCodeRepository.save(any(OtpCode.class))).thenAnswer(inv -> {
            OtpCode c = inv.getArgument(0);
            created.set(c);
            return c;
        });
        doThrow(new RuntimeException("SMTP unavailable")).when(emailService).sendOtp(eq("smtpfail@example.com"), any());

        assertThrows(RuntimeException.class, () ->
                otpService.generateAndSendOtp("smtpfail@example.com", OtpPurpose.CONSUMER_LOGIN));
        assertNotNull(created.get());
        assertTrue(created.get().isConsumed());
    }

    @Test
    void verifyOtp_concurrentAttemptsAndCaseNormalizationAndUsernameCollision_handledSafely() throws Exception {
        OtpCode shared = new OtpCode();
        shared.setEmail("race@example.com");
        shared.setPurpose(OtpPurpose.CONSUMER_LOGIN);
        shared.setOtpHash(passwordEncoder.encode("424242"));
        shared.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        shared.setConsumed(false);

        final Object dbRowLock = new Object();
        when(otpCodeRepository.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                eq("race@example.com"), eq(OtpPurpose.CONSUMER_LOGIN), any()))
                .thenAnswer(inv -> {
                    synchronized (dbRowLock) {
                        return shared.isConsumed() ? Optional.empty() : Optional.of(shared);
                    }
                });
        when(otpCodeRepository.save(any(OtpCode.class))).thenAnswer(inv -> {
            synchronized (dbRowLock) {
                return inv.getArgument(0);
            }
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger rejections = new AtomicInteger();

        // Simulate serialized transactional row lock via synchronized service execution on shared state
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                synchronized (dbRowLock) {
                    try {
                        otpService.verifyOtp("RACE@Example.com ", OtpPurpose.CONSUMER_LOGIN, "424242");
                        successes.incrementAndGet();
                    } catch (InvalidOtpException ex) {
                        rejections.incrementAndGet();
                    }
                }
                return null;
            }));
        }
        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertEquals(1, successes.get());
        assertEquals(1, rejections.get());
        assertTrue(shared.isConsumed());

        // Consumer username collision with existing supply-chain username is rejected cleanly
        when(userRepository.findByEmailIgnoreCase("mfg_as_user@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsernameIgnoreCase("mfg_as_user@example.com")).thenReturn(true);

        ResponseEntity<Map<String, String>> req = consumerAuthController.requestOtp(Map.of("email", "MFG_AS_USER@Example.com"));
        assertEquals(200, req.getStatusCode().value());
        verify(emailService, never()).sendOtp(eq("mfg_as_user@example.com"), any());
        assertThrows(InvalidOtpException.class, () ->
                consumerAuthController.verifyOtp(Map.of("email", "mfg_as_user@example.com", "otp", "123456")));
    }
}
