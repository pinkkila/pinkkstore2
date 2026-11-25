package com.pinkkila.api.wallet;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * A ledger entry, as the history shows it and as {@link WalletService#debit} and {@link WalletService#credit} return
 * it. The idempotency key stays internal.
 *
 * @param amount    signed: positive for coins added, negative for coins spent
 * @param reference what the entry is about, e.g. an order id, or {@code null} for the sign-up bonus
 */
public record WalletEntryResponse(WalletEntryId id, long amount, WalletEntryType type, @Nullable String reference,
                                  Instant createdAt) {
}
