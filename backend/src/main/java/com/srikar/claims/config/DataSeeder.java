package com.srikar.claims.config;

import com.srikar.claims.domain.Role;
import com.srikar.claims.repository.UserRepository;
import com.srikar.claims.service.UserService;
import com.srikar.claims.web.dto.RegisterRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Creates demo accounts on startup (dev/demo only). Disable with {@code app.seed-demo-users=false}.
 * Demo password for every account: {@code Password123!}
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-users", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    public static final String DEMO_PASSWORD = "Password123!";

    private final UserRepository userRepository;
    private final UserService userService;

    public DataSeeder(UserRepository userRepository, UserService userService) {
        this.userRepository = userRepository;
        this.userService = userService;
    }

    @Override
    public void run(String... args) {
        seed("admin", "Alex Admin", "admin@claims.local", Role.ADMIN);
        seed("adjuster1", "Jordan Adjuster", "jordan@claims.local", Role.ADJUSTER);
        seed("adjuster2", "Priya Adjuster", "priya@claims.local", Role.ADJUSTER);
        seed("customer1", "Sam Customer", "sam@example.com", Role.CUSTOMER);
    }

    private void seed(String username, String fullName, String email, Role role) {
        if (!userRepository.existsByUsername(username)) {
            userService.create(new RegisterRequest(username, DEMO_PASSWORD, fullName, email), role);
            log.info("event=DEMO_USER_SEEDED user={} role={}", username, role);
        }
    }
}
