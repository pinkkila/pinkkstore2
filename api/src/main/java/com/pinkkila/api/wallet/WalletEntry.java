package com.pinkkila.api.wallet;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.Objects;

/**
 * One line in a wallet's ledger. Entries are append-only: they're inserted and never updated or deleted.
 * <p>
 * Two things enforce that: {@link #isNew()} is always {@code true}, so {@code save()} always inserts, and
 * {@link WalletEntryRepository} has no update or delete methods. Saving an existing entry again fails on the primary
 * key instead of overwriting it.
 */
@Getter
@Table("wallet_entry")
class WalletEntry implements Persistable<WalletEntryId> {

    @Id
    private final WalletEntryId id;

    // The wallet aggregate this entry belongs to. The typed id marks it as a reference to another aggregate.
    private final WalletId walletId;

    private final long amount;

    private final WalletEntryType type;

    private final @Nullable String reference;

    private final String idempotencyKey;

    private final Instant createdAt;

    @PersistenceCreator
    WalletEntry(WalletEntryId id, WalletId walletId, long amount, WalletEntryType type, @Nullable String reference,
                String idempotencyKey, Instant createdAt) {
        if (amount == 0) {
            throw new IllegalArgumentException("Amount can't be zero");
        }
        this.id = Objects.requireNonNull(id);
        this.walletId = Objects.requireNonNull(walletId);
        this.amount = amount;
        this.type = Objects.requireNonNull(type);
        this.reference = reference;
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    /**
     * @param signedAmount positive for coins added, negative for coins spent
     */
    static WalletEntry create(WalletId walletId, long signedAmount, WalletEntryType type, @Nullable String reference,
                              String idempotencyKey) {
        return new WalletEntry(WalletEntryId.generate(), walletId, signedAmount, type, reference, idempotencyKey,
                Instant.now());
    }

    /**
     * Whether a request repeats this entry exactly. The same idempotency key with other values is a different
     * operation.
     */
    boolean isSameOperation(long signedAmount, WalletEntryType type, @Nullable String reference) {
        return this.amount == signedAmount && this.type == type && Objects.equals(this.reference, reference);
    }

    /**
     * Always {@code true}: an entry is never updated.
     */
    @Override
    public boolean isNew() {
        return true;
    }

}
