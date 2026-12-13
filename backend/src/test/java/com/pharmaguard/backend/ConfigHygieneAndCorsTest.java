package com.pharmaguard.backend;

import com.pharmaguard.backend.security.JwtAuthenticationEntryPoint;
import com.pharmaguard.backend.security.JwtAuthenticationFilter;
import com.pharmaguard.backend.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ConfigHygieneAndCorsTest {

    private Properties loadYaml(String classpathResource) {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource(classpathResource));
        return factory.getObject();
    }

    @Test
    void baseAndProdConfigs_haveNoHardcodedSecurityPasswordsSqlLoggingOrDetailedHealth() {
        Properties base = loadYaml("application.yml");
        assertNull(base.getProperty("spring.security.user.password"));
        assertNull(base.getProperty("spring.security.user.name"));
        assertEquals("false", base.getProperty("spring.jpa.show-sql"));
        assertEquals("false", base.getProperty("spring.jpa.open-in-view"));
        assertEquals("${JPA_DDL_AUTO:validate}", base.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("${ACTUATOR_HEALTH_SHOW_DETAILS:never}", base.getProperty("management.endpoint.health.show-details"));
        assertEquals("${DATABASE_URL}", base.getProperty("spring.datasource.url"));
        assertEquals("${CORS_ALLOWED_ORIGINS:}", base.getProperty("app.cors.allowed-origins"));

        Properties prod = loadYaml("application-prod.yml");
        assertNull(prod.getProperty("spring.security.user.password"));
        assertEquals("false", prod.getProperty("spring.jpa.show-sql"));
        assertEquals("false", prod.getProperty("spring.jpa.open-in-view"));
        assertEquals("never", prod.getProperty("management.endpoint.health.show-details"));

        Properties local = loadYaml("application-local.yml");
        assertNull(local.getProperty("spring.security.user.password"));
        assertEquals("true", local.getProperty("spring.jpa.show-sql"));
        assertEquals("${ACTUATOR_HEALTH_SHOW_DETAILS:always}", local.getProperty("management.endpoint.health.show-details"));
    }

    @Test
    void corsConfigurationSource_usesConfiguredOriginsAndRejectsUnconfiguredLocalhostFallback() {
        SecurityConfig securityConfig = new SecurityConfig(
                mock(JwtAuthenticationFilter.class),
                mock(JwtAuthenticationEntryPoint.class)
        );
        ReflectionTestUtils.setField(
                securityConfig,
                "allowedOriginsRaw",
                "https://pharmaguard.example, https://admin.pharmaguard.example "
        );

        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/public/verify/PKG-1"));
        assertEquals(
                List.of("https://pharmaguard.example", "https://admin.pharmaguard.example"),
                cors.getAllowedOrigins()
        );

        ReflectionTestUtils.setField(securityConfig, "allowedOriginsRaw", "");
        CorsConfigurationSource emptySource = securityConfig.corsConfigurationSource();
        CorsConfiguration emptyCors = emptySource.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/public/verify/PKG-1"));
        assertTrue(emptyCors.getAllowedOrigins().isEmpty());
    }

    @Test
    void envExample_containsSmtpVarsAndSingleJwtSecretPlaceholderWithoutRealCredentials() throws Exception {
        Path envExample = Path.of("..", ".env.example");
        String content = Files.readString(envExample);
        assertTrue(content.contains("SMTP_HOST="));
        assertTrue(content.contains("SMTP_PORT="));
        assertTrue(content.contains("SMTP_USERNAME="));
        assertTrue(content.contains("SMTP_PASSWORD="));
        assertTrue(content.contains("SMTP_FROM_ADDRESS="));
        assertTrue(content.contains("CORS_ALLOWED_ORIGINS="));
        assertTrue(content.contains("SPRING_PROFILES_ACTIVE="));

        long jwtSecretCount = content.lines().filter(line -> line.startsWith("JWT_SECRET=")).count();
        assertEquals(1L, jwtSecretCount);
        assertFalse(content.contains("xsmtpsib-"));
    }
}
