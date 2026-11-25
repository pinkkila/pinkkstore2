package com.pinkkila.api.wallet;

import com.fasterxml.uuid.Generators;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.UUID;

/**
 * A wallet's id, a UUIDv7. Package-private: other modules know a wallet only through its customer's
 * {@code CustomerId}.
 */
record WalletId(@NonNull UUID value) {

    WalletId {
        Objects.requireNonNull(value, "Wallet ID cannot be null");
    }

    static WalletId generate() {
        return new WalletId(Generators.timeBasedEpochGenerator().generate());
    }

    @Override
    public @NonNull String toString() {
        return value.toString();
    }

}
