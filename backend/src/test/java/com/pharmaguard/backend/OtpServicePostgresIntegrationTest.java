package com.pharmaguard.backend;

import com.pharmaguard.backend.exception.InvalidOtpException;
import com.pharmaguard.backend.exception.OtpRateLimitExceededException;
import com.pharmaguard.backend.model.OtpCode;
import com.pharmaguard.backend.model.OtpPurpose;
import com.pharmaguard.backend.repository.OtpCodeRepository;
import com.pharmaguard.backend.service.EmailService;
import com.pharmaguard.backend.service.OtpService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Isolated PostgreSQL integration tests for OtpService transactional concurrency,
 * PESSIMISTIC_WRITE row locking, noRollbackFor attempt-count persistence, and
 * prior-OTP invalidation.
 *
 * <p>Opt-in via environment variable PHARMAGUARD_OTP_PG_URL so standard offline
 * test runs never touch the live development database.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(OtpService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfEnvironmentVariable(named = "PHARMAGUARD_OTP_PG_URL", matches = "^jdbc:postgresql://.+")
class OtpServicePostgresIntegrationTest {

    @TestConfiguration
    static class OtpEncoderTestConfig {
        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder();
        }
    }

    private static final String REQUIRED_PREFIX = "jdbc:postgresql://";
    private static final String REQUIRED_DB_PATH = "/otp_test";
    private static final Set<String> ALLOWED_LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");
    private static final int BLOCKED_DEFAULT_PG_PORT = 5432;

    @DynamicPropertySource
    static void disposablePostgresProperties(DynamicPropertyRegistry registry) {
        String validatedUrl = validateDisposablePostgresUrl(System.getenv("PHARMAGUARD_OTP_PG_URL"));
        registry.add("spring.datasource.url", () -> validatedUrl);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("PHARMAGUARD_OTP_PG_USER", "postgres"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("PHARMAGUARD_OTP_PG_PASSWORD", "test"));
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.sql.init.mode", () -> "never");
    }

    /**
     * Strictly validates that the integration-test JDBC URL targets an isolated local loopback
     * disposable database named exactly {@code otp_test} on a non-default explicit port.
     */
    static String validateDisposablePostgresUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty() || !rawUrl.equals(rawUrl.trim())) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL must be a trimmed non-empty JDBC PostgreSQL URL");
        }
        if (!rawUrl.startsWith(REQUIRED_PREFIX)) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL must start with " + REQUIRED_PREFIX);
        }
        for (int i = 0; i < rawUrl.length(); i++) {
            char ch = rawUrl.charAt(i);
            if (Character.isWhitespace(ch) || Character.isISOControl(ch)) {
                throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL must not contain whitespace or control characters");
            }
        }

        final URI uri;
        try {
            uri = new URI(rawUrl.substring("jdbc:".length()));
        } catch (URISyntaxException ex) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL is malformed: " + ex.getMessage(), ex);
        }

        if (!"postgresql".equals(uri.getScheme()) || uri.getRawFragment() != null) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL must be a valid postgresql JDBC URI without fragments");
        }
        String rawAuthority = uri.getRawAuthority();
        if (rawAuthority == null || rawAuthority.isEmpty() || uri.getRawUserInfo() != null
                || rawAuthority.contains(",") || rawAuthority.contains("@")) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL must specify a single loopback host without userinfo or failover hosts");
        }

        String host = uri.getHost();
        if (host == null || !ALLOWED_LOOPBACK_HOSTS.contains(host.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL host must be localhost, 127.0.0.1, or [::1]");
        }

        int port = uri.getPort();
        if (port <= 0 || port > 65535 || port == BLOCKED_DEFAULT_PG_PORT) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL must specify an explicit non-default port (!= 5432)");
        }
        int colonIdx = host.startsWith("[") ? rawAuthority.indexOf("]:") + 1 : rawAuthority.lastIndexOf(':');
        if (colonIdx < 0 || !String.valueOf(port).equals(rawAuthority.substring(colonIdx + 1))) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL port syntax is invalid or ambiguous");
        }

        if (!REQUIRED_DB_PATH.equals(uri.getRawPath())) {
            throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL database name must be exactly 'otp_test'");
        }

        String rawQuery = uri.getRawQuery();
        if (rawQuery != null) {
            if (rawQuery.isEmpty() || rawQuery.toLowerCase(Locale.ROOT).contains("currentschema")
                    || rawQuery.toLowerCase(Locale.ROOT).contains("options=")) {
                throw new IllegalStateException("PHARMAGUARD_OTP_PG_URL contains unsupported or ambiguous query parameters");
            }
        }

        return rawUrl;
    }

    @Autowired
    private OtpService otpService;

    @Autowired
    private OtpCodeRepository otpCodeRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private EmailService emailService;

    @BeforeEach
    @AfterEach
    void cleanOtpTable() {
        otpCodeRepository.deleteAll();
    }

    @Test
    void verifyOtp_concurrentThreadsUnderPostgresPessimisticLock_allowsSingleConsumptionAndBlocksWhileLocked() throws Exception {
        otpService.generateAndSendOtp("Concurrency@Example.com", OtpPurpose.CONSUMER_LOGIN);
        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtp(eq("concurrency@example.com"), otpCaptor.capture());
        String issuedOtp = otpCaptor.getValue();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger rejections = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try {
                    otpService.verifyOtp("CONCURRENCY@example.com", OtpPurpose.CONSUMER_LOGIN, issuedOtp);
                    successes.incrementAndGet();
                } catch (InvalidOtpException ex) {
                    rejections.incrementAndGet();
                }
                return null;
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertEquals(1, successes.get());
        assertEquals(1, rejections.get());
        List<OtpCode> rows = otpCodeRepository.findAll();
        assertEquals(1, rows.size());
        assertTrue(rows.get(0).isConsumed());
        assertEquals(1, rows.get(0).getAttemptCount());

        // Verify SELECT ... FOR UPDATE row lock genuinely serializes a competing verifyOtp transaction
        otpService.generateAndSendOtp("lockcheck@example.com", OtpPurpose.SUPPLY_CHAIN_2FA);
        ArgumentCaptor<String> lockOtpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtp(eq("lockcheck@example.com"), lockOtpCaptor.capture());
        String lockOtp = lockOtpCaptor.getValue();

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        ExecutorService lockPool = Executors.newSingleThreadExecutor();
        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);

        Future<Long> holderFuture = lockPool.submit(() -> txTemplate.execute(status -> {
            OtpCode locked = otpCodeRepository
                    .findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                            "lockcheck@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, LocalDateTime.now())
                    .orElseThrow();
            lockAcquired.countDown();
            try {
                assertTrue(releaseLock.await(5, TimeUnit.SECONDS));
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            locked.setConsumed(true);
            otpCodeRepository.save(locked);
            return System.nanoTime();
        }));

        assertTrue(lockAcquired.await(5, TimeUnit.SECONDS));
        releaseLock.countDown();
        long startWaitNs = System.nanoTime();
        assertThrows(InvalidOtpException.class,
                () -> otpService.verifyOtp("lockcheck@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, lockOtp));
        long verifyCompletedNs = System.nanoTime();
        long holderCommittedNs = holderFuture.get(10, TimeUnit.SECONDS);
        lockPool.shutdownNow();

        assertTrue(verifyCompletedNs >= startWaitNs + TimeUnit.MILLISECONDS.toNanos(150),
                "verifyOtp should wait on PostgreSQL PESSIMISTIC_WRITE lock rather than reading stale unlocked state");
        assertNotNull(holderCommittedNs);
    }

    @Test
    void verifyOtp_failedAttempts_persistAcrossTransactionsViaNoRollbackFor() {
        otpService.generateAndSendOtp("attempts@example.com", OtpPurpose.SUPPLY_CHAIN_2FA);

        for (int expectedAttempt = 1; expectedAttempt <= 5; expectedAttempt++) {
            assertThrows(InvalidOtpException.class,
                    () -> otpService.verifyOtp("attempts@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, "000000"));
            OtpCode latest = otpCodeRepository.findAll().get(0);
            assertEquals(expectedAttempt, latest.getAttemptCount());
            assertFalse(latest.isConsumed());
        }

        assertThrows(OtpRateLimitExceededException.class,
                () -> otpService.verifyOtp("attempts@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, "000000"));
    }

    @Test
    void generateAndSendOtp_reissueInvalidatesPriorOtpAndSmtpFailureMarksNewOtpUnusable() {
        otpService.generateAndSendOtp("reissue@example.com", OtpPurpose.SUPPLY_CHAIN_2FA);
        otpService.generateAndSendOtp("reissue@example.com", OtpPurpose.SUPPLY_CHAIN_2FA);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendOtp(eq("reissue@example.com"), captor.capture());
        String firstOtp = captor.getAllValues().get(0);
        String secondOtp = captor.getAllValues().get(1);

        List<OtpCode> stored = otpCodeRepository.findAll();
        assertEquals(2, stored.size());
        long consumedCount = stored.stream().filter(OtpCode::isConsumed).count();
        assertEquals(1, consumedCount);

        assertThrows(InvalidOtpException.class,
                () -> otpService.verifyOtp("reissue@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, firstOtp));

        otpService.verifyOtp("reissue@example.com", OtpPurpose.SUPPLY_CHAIN_2FA, secondOtp);
        assertEquals(2, otpCodeRepository.findAll().stream().filter(OtpCode::isConsumed).count());

        doThrow(new RuntimeException("SMTP failure")).when(emailService).sendOtp(eq("smtp-err@example.com"), any());
        assertThrows(RuntimeException.class,
                () -> otpService.generateAndSendOtp("smtp-err@example.com", OtpPurpose.CONSUMER_LOGIN));
        List<OtpCode> smtpFailedRows = otpCodeRepository.findAll().stream()
                .filter(r -> "smtp-err@example.com".equals(r.getEmail()))
                .toList();
        assertEquals(1, smtpFailedRows.size());
        assertTrue(smtpFailedRows.get(0).isConsumed());
    }
}
