package com.pinkkila.authserver.account;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates demo accounts for local development. Runs only with the {@code dev} profile, which production never
 * activates, so these accounts never exist there.
 */
@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
class DevDataSeeder implements ApplicationRunner {

    static final String DEMO_PASSWORD = "password";

    private final UserAccountRepository accounts;

    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        String passwordHash = passwordEncoder.encode(DEMO_PASSWORD);
        createIfMissing(UserAccount.newCustomer("customer@pinkkstore.dev", passwordHash));
        createIfMissing(UserAccount.newEmployee("employee@pinkkstore.dev", passwordHash));
    }

    private void createIfMissing(UserAccount account) {
        if (accounts.existsByEmail(account.getEmail())) {
            return;
        }
        UserAccount saved = accounts.save(account);
        log.info("Created demo account: userId={}, roles={}", saved.getId(), saved.roleNames());
    }

}
