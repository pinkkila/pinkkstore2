package com.pinkkila.api.customers;

import com.pinkkila.api.TestcontainersConfiguration;
import com.pinkkila.api.shared.jdbc.JdbcConversionConfig;
import com.pinkkila.api.shared.security.UserId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.annotation.Import;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The repository's own insert and update queries. Parallel calls are tested through the service in
 * {@link CustomerProvisioningTests}.
 * <p>
 * {@code @DataJdbcTest} doesn't scan configuration classes or components, so the typed id converters are imported.
 * {@code JdbcConversionConfig} brings {@code UserId}'s.
 */
@DataJdbcTest
@Import({TestcontainersConfiguration.class, JdbcConversionConfig.class, CustomersJdbcConverters.class})
@DisplayName("Customer repository")
class CustomerRepositoryTests {

    @Autowired
    private CustomerRepository repository;

    @Test
    @DisplayName("Should insert a new customer and find it by subject")
    void insertIfAbsent_NewSubject_Inserts() {
        CustomerId id = CustomerId.generate();
        UserId subject = randomUserId();

        boolean inserted = repository.insertIfAbsent(id, subject, "alice@example.com");

        assertThat(inserted).isTrue();
        Customer found = repository.findBySubject(subject).orElseThrow();
        assertThat(found.getId()).isEqualTo(id);
        assertThat(found.getSubject()).isEqualTo(subject);
        assertThat(found.getEmail()).isEqualTo("alice@example.com");
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getVersion()).isZero();
    }

    @Test
    @DisplayName("Should insert nothing when the subject already has a customer")
    void insertIfAbsent_ExistingSubject_InsertsNothing() {
        UserId subject = randomUserId();
        CustomerId firstId = CustomerId.generate();
        repository.insertIfAbsent(firstId, subject, "bob@example.com");

        CustomerId secondId = CustomerId.generate();
        boolean inserted = repository.insertIfAbsent(secondId, subject, "other@example.com");

        assertThat(inserted).isFalse();
        Customer found = repository.findBySubject(subject).orElseThrow();
        assertThat(found.getId()).isEqualTo(firstId);
        assertThat(found.getEmail()).isEqualTo("bob@example.com");
        assertThat(repository.findById(secondId)).isEmpty();
    }

    @Test
    @DisplayName("Should update the email and the version only when the email is different")
    void updateEmail_ChangesOnlyADifferentEmail() {
        UserId subject = randomUserId();
        repository.insertIfAbsent(CustomerId.generate(), subject, "carol@example.com");

        assertThat(repository.updateEmail(subject, "carol@example.com")).isFalse();
        assertThat(repository.updateEmail(subject, "carol.new@example.com")).isTrue();

        Customer found = repository.findBySubject(subject).orElseThrow();
        assertThat(found.getEmail()).isEqualTo("carol.new@example.com");
        assertThat(found.getVersion()).isEqualTo(1);
    }

    private static UserId randomUserId() {
        return new UserId(UUID.randomUUID());
    }

}
