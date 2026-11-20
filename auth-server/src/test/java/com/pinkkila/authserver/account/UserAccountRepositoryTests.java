package com.pinkkila.authserver.account;

import com.pinkkila.authserver.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJdbcTest
@Import(TestcontainersConfiguration.class)
@DisplayName("User account repository")
class UserAccountRepositoryTests {

    @Autowired
    private UserAccountRepository repository;

    @Test
    @DisplayName("Should save a customer and load it by email with the CUSTOMER role")
    void save_Customer_CanBeFoundByEmail() {
        UserAccount saved = repository.save(UserAccount.newCustomer("Alice@Example.com ", "{bcrypt}hash"));

        UserAccount found = repository.findByEmail("alice@example.com").orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getEmail()).isEqualTo("alice@example.com");
        assertThat(found.getPasswordHash()).isEqualTo("{bcrypt}hash");
        assertThat(found.isEnabled()).isTrue();
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.roleNames()).containsExactly("CUSTOMER");
        assertThat(found.getVersion()).isNotNull();
    }

    @Test
    @DisplayName("Should keep roles and increase the version when an existing account is updated")
    void save_ExistingAccount_UpdatesAndKeepsRoles() {
        UserAccount saved = repository.save(UserAccount.newEmployee("bob@example.com", "{bcrypt}hash"));

        UserAccount updated = repository.save(saved.disable());

        UserAccount found = repository.findById(saved.getId()).orElseThrow();
        assertThat(found.isEnabled()).isFalse();
        assertThat(found.roleNames()).containsExactly("EMPLOYEE");
        assertThat(updated.getVersion()).isGreaterThan(saved.getVersion());
    }

    @Test
    @DisplayName("Should reject a second account whose email differs only in letter case")
    void save_DuplicateEmailInDifferentCase_IsRejected() {
        repository.save(UserAccount.newCustomer("carol@example.com", "{bcrypt}hash"));

        // The factory lower-cases emails, so build the duplicate directly to test the database's unique index
        UserAccount duplicate = new UserAccount(UserId.generate(), "CAROL@example.com", "{bcrypt}hash", true,
                Instant.now(), Set.of(new UserAccountRole(Role.CUSTOMER)), null);

        assertThatThrownBy(() -> repository.save(duplicate)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("Should report whether an email is already registered")
    void existsByEmail_ReturnsWhetherRegistered() {
        repository.save(UserAccount.newCustomer("dave@example.com", "{bcrypt}hash"));

        assertThat(repository.existsByEmail("dave@example.com")).isTrue();
        assertThat(repository.existsByEmail("nobody@example.com")).isFalse();
    }

}
