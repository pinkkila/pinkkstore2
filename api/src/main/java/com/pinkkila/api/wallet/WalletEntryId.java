package com.pinkkila.api.wallet;

import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.uuid.Generators;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.UUID;

/**
 * A ledger entry's id, a UUIDv7. Public, because {@link WalletService#debit} and {@link WalletService#credit} return
 * the entry, and an order can keep its id later.
 */
public record WalletEntryId(@JsonValue @NonNull UUID value) {

    public WalletEntryId {
        Objects.requireNonNull(value, "Wallet entry ID cannot be null");
    }

    public static WalletEntryId generate() {
        return new WalletEntryId(Generators.timeBasedEpochGenerator().generate());
    }

    @Override
    public @NonNull String toString() {
        return value.toString();
    }

}
