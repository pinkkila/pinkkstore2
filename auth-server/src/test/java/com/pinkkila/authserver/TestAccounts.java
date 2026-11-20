package com.pinkkila.authserver;

import com.pinkkila.authserver.account.UserAccount;
import com.pinkkila.authserver.account.UserAccountRepository;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

/**
 * Creates accounts with unique emails, so tests sharing one database don't affect each other.
 */
@TestComponent
public class TestAccounts {

    public static final String PASSWORD = "correct horse battery staple";

    private final UserAccountRepository accounts;

    private final PasswordEncoder passwordEncoder;

    TestAccounts(UserAccountRepository accounts, PasswordEncoder passwordEncoder) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
    }

    public UserAccount customer() {
        return accounts.save(UserAccount.newCustomer(uniqueEmail(), passwordEncoder.encode(PASSWORD)));
    }

    public UserAccount employee() {
        return accounts.save(UserAccount.newEmployee(uniqueEmail(), passwordEncoder.encode(PASSWORD)));
    }

    public UserAccount disable(UserAccount account) {
        UserAccount current = accounts.findById(account.getId()).orElseThrow();
        return accounts.save(current.disable());
    }

    public static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

}
