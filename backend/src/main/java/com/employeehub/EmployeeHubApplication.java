package com.employeehub;

import com.employeehub.user.AppUser;
import com.employeehub.user.AppUserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Value;
import com.employeehub.security.ProductionConfigurationInitializer;

@SpringBootApplication
@EnableScheduling
public class EmployeeHubApplication implements CommandLineRunner {
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    @Value("${app.bootstrap.admin-email:}") private String adminEmail;
    @Value("${app.bootstrap.admin-password:}") private String adminPassword;
    @Value("${app.bootstrap.admin-name:System Administrator}") private String adminName;

    public EmployeeHubApplication(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(EmployeeHubApplication.class);
        application.addInitializers(new ProductionConfigurationInitializer());
        application.run(args);
    }

    @Override
    public void run(String... args) {
        if (adminEmail.isBlank() && adminPassword.isBlank()) return;
        if (adminEmail.isBlank() || adminPassword.isBlank() || adminPassword.length() < 12) {
            throw new IllegalStateException("Set both BOOTSTRAP_ADMIN_EMAIL and a BOOTSTRAP_ADMIN_PASSWORD of at least 12 characters.");
        }
        if (!users.existsByEmailIgnoreCase(adminEmail)) {
            users.save(new AppUser(adminName, adminEmail, passwordEncoder.encode(adminPassword), AppUser.Role.SUPER_ADMIN));
        }
    }
}
