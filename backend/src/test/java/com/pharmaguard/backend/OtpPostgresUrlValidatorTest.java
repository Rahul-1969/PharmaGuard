package com.pharmaguard.backend;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OtpPostgresUrlValidatorTest {

    @Test
    void acceptsExplicitLoopbackNonDefaultPortAndExactOtpTestDatabase() {
        String[] acceptedUrls = {
                "jdbc:postgresql://127.0.0.1:55432/otp_test",
                "jdbc:postgresql://localhost:55432/otp_test",
                "jdbc:postgresql://[::1]:55432/otp_test",
                "jdbc:postgresql://localhost:55432/otp_test?sslmode=disable"
        };
        for (String url : acceptedUrls) {
            assertEquals(url, OtpServicePostgresIntegrationTest.validateDisposablePostgresUrl(url),
                    "Expected disposable test URL to be accepted: " + url);
        }
    }

    @Test
    void rejectsMissingPortDefaultPortWrongDbRemoteHostAndMalformedUrls() {
        String[] rejectedUrls = {
                null,
                "",
                "   ",
                " jdbc:postgresql://127.0.0.1:55432/otp_test ",
                "jdbc:postgresql://localhost/otp_test",
                "jdbc:postgresql://localhost:/otp_test",
                "jdbc:postgresql://localhost:5432/otp_test",
                "jdbc:postgresql://127.0.0.1:5432/otp_test",
                "jdbc:postgresql://[::1]:5432/otp_test",
                "jdbc:postgresql://localhost:5432/pharmaguard",
                "jdbc:postgresql://localhost/pharmaguard?sslmode=disable",
                "jdbc:postgresql://localhost:55432/pharmaguard",
                "jdbc:postgresql://localhost:55432/PHARMAGUARD",
                "jdbc:postgresql://localhost:55432/OTP_TEST",
                "jdbc:postgresql://localhost:55432/otp_test/",
                "jdbc:postgresql://localhost:55432/otp_test/extra",
                "jdbc:postgresql://example.com:55432/otp_test",
                "jdbc:postgresql://0.0.0.0:55432/otp_test",
                "jdbc:postgresql://127.0.0.1:55432,localhost:55432/otp_test",
                "jdbc:postgresql://otp_test@localhost:55432/otp_test",
                "jdbc:postgresql://localhost:55432/otp_test#",
                "jdbc:postgresql://localhost:55432/otp_test?currentSchema=public",
                "jdbc:h2:mem:otp_test",
                "postgresql://127.0.0.1:55432/otp_test",
                "jdbc:postgresql://localhost:notaport/otp_test"
        };
        for (String url : rejectedUrls) {
            assertThrows(IllegalStateException.class,
                    () -> OtpServicePostgresIntegrationTest.validateDisposablePostgresUrl(url),
                    "Expected unsafe or malformed URL to be rejected: " + url);
        }
    }
}
