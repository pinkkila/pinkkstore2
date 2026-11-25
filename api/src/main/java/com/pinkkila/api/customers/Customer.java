package com.pinkkila.api.customers;

import com.pinkkila.api.shared.security.UserId;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.InsertOnlyProperty;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.Objects;

/**
 * A customer's profile in the api. The identity itself (email, password, roles) belongs to auth-server.
 * <p>
 * Package-private: other modules know a customer only by its {@link CustomerId}, so the email stays in this module.
 * <p>
 * Rows are inserted and updated by {@link CustomerRepository}'s own queries, which make parallel requests safe. The
 * version still gives optimistic locking to anything that saves the entity, such as the CRM later.
 */
@Getter
@Table("customer")
class Customer {

    @Id
    private final CustomerId id;

    private final UserId subject;

    private final String email;

    @InsertOnlyProperty
    private final Instant createdAt;

    @Version
    private final @Nullable Long version;

    @PersistenceCreator
    Customer(CustomerId id, UserId subject, String email, Instant createdAt, @Nullable Long version) {
        this.id = Objects.requireNonNull(id);
        this.subject = Objects.requireNonNull(subject);
        this.email = Objects.requireNonNull(email);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.version = version;
    }

    /**
     * Used by Spring Data JDBC to set the new version after a save.
     */
    Customer withVersion(Long version) {
        return new Customer(id, subject, email, createdAt, version);
    }

}
