package com.pinkkila.authserver.account;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Self-service sign-up. It always creates a {@link Role#CUSTOMER}: employees are never created through sign-up.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final UserAccountRepository accounts;

    private final PasswordEncoder passwordEncoder;

    public UserId registerCustomer(String email, String rawPassword) {
        String normalizedEmail = UserAccount.normalizeEmail(email);
        if (accounts.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyRegisteredException();
        }
        UserAccount saved;
        try {
            saved = accounts.save(UserAccount.newCustomer(normalizedEmail, passwordEncoder.encode(rawPassword)));
        } catch (DuplicateKeyException ex) {
            // Two sign-ups with the same email at the same time: the database's unique index stops the second one
            throw new EmailAlreadyRegisteredException();
        }
        log.info("Customer registered: userId={}", saved.getId());
        return saved.getId();
    }

}
