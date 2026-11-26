package com.employeehub.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionSecurityConfigurationTest {
    private static final String TEST_JWT_SECRET = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void productionConfigurationStartsWithExplicitValidSettings() {
        try (ConfigurableApplicationContext ignored = startProduction(
                "--DATABASE_URL=jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                "--DATABASE_USER=synthetic-runtime-user",
                "--DATABASE_PASSWORD=synthetic-test-password",
                "--MIGRATION_DATABASE_URL=jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                "--MIGRATION_DATABASE_USER=synthetic-migration-user",
                "--MIGRATION_DATABASE_PASSWORD=synthetic-test-migration-password",
                "--JWT_SECRET=" + TEST_JWT_SECRET,
                "--CORS_ALLOWED_ORIGIN=https://employeehub.example.test",
                "--STORAGE_LOCATION=C:\\employeehub-test-private-storage")) {
            assertEquals("never", ignored.getEnvironment().getProperty("server.error.include-message"));
            assertEquals("never", ignored.getEnvironment().getProperty("server.error.include-stacktrace"));
            assertEquals("jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                    ignored.getEnvironment().getProperty("spring.datasource.url"));
            assertEquals("synthetic-runtime-user",
                    ignored.getEnvironment().getProperty("spring.datasource.username"));
            assertEquals("jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                    ignored.getEnvironment().getProperty("spring.flyway.url"));
            assertEquals("synthetic-migration-user",
                    ignored.getEnvironment().getProperty("spring.flyway.user"));
            assertEquals("synthetic-test-migration-password",
                    ignored.getEnvironment().getProperty("spring.flyway.password"));
            ApiExceptionHandler handler = ignored.getBean(ApiExceptionHandler.class);
            var response = handler.handleStatus(new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "synthetic internal detail"));
            assertEquals("An unexpected error occurred. Please try again.",
                    response.getBody().message());
        }
    }

    @Test
    void productionConfigurationFailsClearlyWhenRequiredSettingsAreMissing() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> startProduction());

        assertTrue(exception.getMessage().contains("DATABASE_URL"));
        assertTrue(exception.getMessage().contains("DATABASE_USER"));
        assertTrue(exception.getMessage().contains("DATABASE_PASSWORD"));
        assertTrue(exception.getMessage().contains("MIGRATION_DATABASE_URL"));
        assertTrue(exception.getMessage().contains("MIGRATION_DATABASE_USER"));
        assertTrue(exception.getMessage().contains("MIGRATION_DATABASE_PASSWORD"));
        assertTrue(exception.getMessage().contains("JWT_SECRET"));
        assertTrue(exception.getMessage().contains("CORS_ALLOWED_ORIGIN"));
        assertTrue(exception.getMessage().contains("STORAGE_LOCATION"));
        assertFalse(exception.getMessage().contains("synthetic-test-password"));
    }

    @Test
    void productionConfigurationRejectsInvalidJwtAndNonHttpsCorsOrigin() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> startProduction(
                        "--DATABASE_URL=jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                        "--DATABASE_USER=synthetic-runtime-user",
                        "--DATABASE_PASSWORD=synthetic-test-password",
                        "--MIGRATION_DATABASE_URL=jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                        "--MIGRATION_DATABASE_USER=synthetic-migration-user",
                        "--MIGRATION_DATABASE_PASSWORD=synthetic-test-migration-password",
                        "--JWT_SECRET=not-valid-base64",
                        "--CORS_ALLOWED_ORIGIN=http://employeehub.example.test",
                        "--STORAGE_LOCATION=C:\\employeehub-test-private-storage"));

        assertTrue(exception.getMessage().contains("JWT_SECRET"));
        assertTrue(exception.getMessage().contains("CORS_ALLOWED_ORIGIN"));
        assertFalse(exception.getMessage().contains("synthetic-test-password"));
        assertFalse(exception.getMessage().contains("not-valid-base64"));
    }

    @Test
    void productionConfigurationRejectsSharedRuntimeAndMigrationRole() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> startProduction(
                        "--DATABASE_URL=jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                        "--DATABASE_USER=shared-role",
                        "--DATABASE_PASSWORD=synthetic-test-password",
                        "--MIGRATION_DATABASE_URL=jdbc:postgresql://db.example.test:5432/employeehub?sslmode=verify-full",
                        "--MIGRATION_DATABASE_USER=shared-role",
                        "--MIGRATION_DATABASE_PASSWORD=synthetic-test-migration-password",
                        "--JWT_SECRET=" + TEST_JWT_SECRET,
                        "--CORS_ALLOWED_ORIGIN=https://employeehub.example.test",
                        "--STORAGE_LOCATION=C:\\employeehub-test-private-storage"));

        assertTrue(exception.getMessage().contains("must be different roles"));
    }

    @Test
    void productionApiErrorsDoNotExposeInternalExceptionMessages() {
        ApiExceptionHandler handler = new ApiExceptionHandler(false);

        var statusResponse = handler.handleStatus(new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR, "jdbc:postgresql://secret-host/internal-db"));
        var unexpectedResponse = handler.handleUnexpected(
                new IllegalStateException("C:\\private\\path\\secret-config.yml"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, statusResponse.getStatusCode());
        assertEquals("An unexpected error occurred. Please try again.",
                statusResponse.getBody().message());
        assertFalse(statusResponse.getBody().message().contains("secret-host"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, unexpectedResponse.getStatusCode());
        assertEquals("An unexpected error occurred. Please try again.",
                unexpectedResponse.getBody().message());
        assertFalse(unexpectedResponse.getBody().message().contains("secret-config.yml"));
    }

    @Test
    void productionAccessDeniedRemainsForbiddenWithSafeMessage() {
        ApiExceptionHandler handler = new ApiExceptionHandler(false);
        var response = handler.handleAccessDenied();

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals("You are not allowed to perform this action.", response.getBody().message());
    }

    @Test
    void developmentApiStatusReasonsRemainAvailableForExistingClientFeedback() {
        ApiExceptionHandler handler = new ApiExceptionHandler(true);
        var response = handler.handleStatus(new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "The selected department is inactive."));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("The selected department is inactive.", response.getBody().message());
    }

    private ConfigurableApplicationContext startProduction(String... arguments) {
        return new SpringApplicationBuilder(StartupProbe.class)
                .web(WebApplicationType.NONE)
                .profiles("prod")
                .initializers(new ProductionConfigurationInitializer())
                .run(arguments);
    }

    @Configuration(proxyBeanMethods = false)
    @Import(ApiExceptionHandler.class)
    static class StartupProbe {}
}
