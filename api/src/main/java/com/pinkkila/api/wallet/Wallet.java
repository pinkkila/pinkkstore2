package com.pinkkila.api.wallet;

import com.pinkkila.api.customers.CustomerId;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import java.util.Objects;

/**
 * A customer's coin wallet: the balance, a cached sum of its {@link WalletEntry WalletEntries}.
 * <p>
 * A separate aggregate from its entries. Spring Data JDBC rewrites an aggregate's collections on every save (delete
 * and re-insert), which would rewrite the history and break "append only". So the entries aren't a collection here.
 * <p>
 * Instances are immutable. The version gives optimistic locking: a save fails with
 * {@code OptimisticLockingFailureException} if another transaction changed the wallet since it was loaded.
 */
@Getter
@Table("wallet")
class Wallet {

    @Id
    private final WalletId id;

    private final CustomerId customerId;

    private final long balance;

    @Version
    private final @Nullable Long version;

    @PersistenceCreator
    Wallet(WalletId id, CustomerId customerId, long balance, @Nullable Long version) {
        if (balance < 0) {
            throw new IllegalArgumentException("Balance can't be negative, was " + balance);
        }
        this.id = Objects.requireNonNull(id);
        this.customerId = Objects.requireNonNull(customerId);
        this.balance = balance;
        this.version = version;
    }

    /**
     * @param signedAmount positive to add coins, negative to spend them
     * @throws InsufficientCoinsException if the balance would go below zero
     */
    Wallet apply(long signedAmount) {
        long newBalance = Math.addExact(balance, signedAmount);
        if (newBalance < 0) {
            throw new InsufficientCoinsException(balance, -signedAmount);
        }
        return new Wallet(id, customerId, newBalance, version);
    }

    /**
     * Used by Spring Data JDBC to set the new version after a save.
     */
    Wallet withVersion(Long version) {
        return new Wallet(id, customerId, balance, version);
    }

}
