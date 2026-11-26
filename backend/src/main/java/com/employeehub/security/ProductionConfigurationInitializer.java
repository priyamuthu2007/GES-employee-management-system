package com.employeehub.security;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

import java.net.URI;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public class ProductionConfigurationInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        if (!context.getEnvironment().acceptsProfiles(Profiles.of("prod"))) return;

        var properties = context.getEnvironment();
        List<String> problems = new ArrayList<>();
        String databaseUrl = properties.getProperty("spring.datasource.url", "").trim();
        String databaseUser = properties.getProperty("spring.datasource.username", "").trim();
        String databasePassword = properties.getProperty("spring.datasource.password", "").trim();
        String migrationUrl = properties.getProperty("spring.flyway.url", "").trim();
        String migrationUser = properties.getProperty("spring.flyway.user", "").trim();
        String migrationPassword = properties.getProperty("spring.flyway.password", "").trim();
        String jwtSecret = properties.getProperty("app.jwt.secret", "").trim();
        String corsOrigin = properties.getProperty("app.cors.allowed-origin", "").trim();
        String storageLocation = properties.getProperty("app.storage.location", "").trim();

        if (!isSecureDatabaseUrl(databaseUrl)) {
            problems.add("DATABASE_URL must be a PostgreSQL JDBC URL using sslmode=verify-full without embedded credentials.");
        }
        if (databaseUser.isEmpty()) problems.add("DATABASE_USER is required.");
        if (databasePassword.isEmpty()) problems.add("DATABASE_PASSWORD is required.");
        if (!isSecureDatabaseUrl(migrationUrl)) {
            problems.add("MIGRATION_DATABASE_URL must target the runtime PostgreSQL database using sslmode=verify-full.");
        }
        if (migrationUser.isEmpty()) problems.add("MIGRATION_DATABASE_USER is required.");
        if (migrationPassword.isEmpty()) problems.add("MIGRATION_DATABASE_PASSWORD is required.");
        if (!databaseUser.isEmpty() && databaseUser.equals(migrationUser)) {
            problems.add("DATABASE_USER and MIGRATION_DATABASE_USER must be different roles.");
        }
        if (!databasePassword.isEmpty() && databasePassword.equals(migrationPassword)) {
            problems.add("Runtime and migration credentials must use different passwords.");
        }
        if (isSecureDatabaseUrl(databaseUrl) && isSecureDatabaseUrl(migrationUrl)
                && !sameDatabaseTarget(databaseUrl, migrationUrl)) {
            problems.add("MIGRATION_DATABASE_URL must target the same database as DATABASE_URL.");
        }
        if (!isValidJwtSecret(jwtSecret)) {
            problems.add("JWT_SECRET must be valid Base64 encoding of at least 32 random bytes.");
        }
        if (!isSecureOrigin(corsOrigin)) {
            problems.add("CORS_ALLOWED_ORIGIN must be one explicit HTTPS origin.");
        }
        boolean validStorageLocation;
        try {
            validStorageLocation = !storageLocation.isEmpty()
                    && java.nio.file.Path.of(storageLocation).isAbsolute();
        } catch (java.nio.file.InvalidPathException exception) {
            validStorageLocation = false;
        }
        if (!validStorageLocation) {
            problems.add("STORAGE_LOCATION must be an explicit absolute private-storage path.");
        }

        if (!problems.isEmpty()) {
            throw new IllegalStateException("Invalid production configuration: " + String.join(" ", problems));
        }
    }

    private boolean isValidJwtSecret(String secret) {
        if (secret.isEmpty()) return false;
        try {
            return Base64.getDecoder().decode(secret).length >= 32;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean isSecureDatabaseUrl(String databaseUrl) {
        if (!databaseUrl.startsWith("jdbc:postgresql://")) return false;
        try {
            URI uri = URI.create(databaseUrl.substring("jdbc:".length()));
            if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null) return false;
            String query = uri.getRawQuery();
            if (query == null) return false;
            boolean verifyFull = false;
            for (String parameter : query.split("&")) {
                String[] pair = parameter.split("=", 2);
                if (pair.length != 2) continue;
                String name = pair[0].toLowerCase(java.util.Locale.ROOT);
                if (name.equals("user") || name.equals("password") || name.equals("sslpassword")) return false;
                if (name.equals("sslmode") && pair[1].equalsIgnoreCase("verify-full")) verifyFull = true;
            }
            return verifyFull;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean sameDatabaseTarget(String firstUrl, String secondUrl) {
        try {
            URI first = URI.create(firstUrl.substring("jdbc:".length()));
            URI second = URI.create(secondUrl.substring("jdbc:".length()));
            int firstPort = first.getPort() < 0 ? 5432 : first.getPort();
            int secondPort = second.getPort() < 0 ? 5432 : second.getPort();
            return first.getHost().equalsIgnoreCase(second.getHost())
                    && firstPort == secondPort
                    && first.getPath().equals(second.getPath());
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean isSecureOrigin(String origin) {
        if (origin.isEmpty()) return false;
        try {
            URI uri = URI.create(origin);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null
                    && uri.getRawUserInfo() == null
                    && (uri.getRawPath() == null || uri.getRawPath().isEmpty())
                    && uri.getRawQuery() == null
                    && uri.getRawFragment() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
