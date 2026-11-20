package com.pinkkila.authserver.account;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.InsertOnlyProperty;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * A user's identity: email, password hash, roles and whether the account is enabled.
 * <p>
 * Instances are immutable. Changes return a new instance, which is then saved. A {@code null} version means the
 * account hasn't been saved yet, so {@code save()} inserts it. After that, the version gives optimistic locking.
 */
@Getter
@Table("user_account")
public class UserAccount {

    @Id
    private final UserId id;

    private final String email;

    private final String passwordHash;

    private final boolean enabled;

    @InsertOnlyProperty
    private final Instant createdAt;

    @MappedCollection(idColumn = "user_account_id")
    private final Set<UserAccountRole> roles;

    @Version
    private final @Nullable Long version;

    @PersistenceCreator
    UserAccount(UserId id, String email, String passwordHash, boolean enabled, Instant createdAt,
                Set<UserAccountRole> roles, @Nullable Long version) {
        this.id = Objects.requireNonNull(id);
        this.email = Objects.requireNonNull(email);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.enabled = enabled;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.roles = Set.copyOf(roles);
        this.version = version;
    }

    public static UserAccount newCustomer(String email, String passwordHash) {
        return create(email, passwordHash, Role.CUSTOMER);
    }

    public static UserAccount newEmployee(String email, String passwordHash) {
        return create(email, passwordHash, Role.EMPLOYEE);
    }

    private static UserAccount create(String email, String passwordHash, Role role) {
        return new UserAccount(UserId.generate(), normalizeEmail(email), passwordHash, true, Instant.now(),
                Set.of(new UserAccountRole(role)), null);
    }

    /**
     * Emails are stored and looked up lower-cased, so letter case never matters.
     */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public UserAccount disable() {
        return new UserAccount(id, email, passwordHash, false, createdAt, roles, version);
    }

    /**
     * Role names sorted alphabetically, e.g. {@code ["CUSTOMER"]}, for the {@code roles} token claim.
     */
    public List<String> roleNames() {
        return roles.stream()
                .map(UserAccountRole::role)
                .map(Role::name)
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    public boolean hasRole(Role role) {
        return roles.contains(new UserAccountRole(role));
    }

    /**
     * Used by Spring Data JDBC to set the new version after a save.
     */
    UserAccount withVersion(Long version) {
        return new UserAccount(id, email, passwordHash, enabled, createdAt, roles, version);
    }

}
