package com.pinkkila.api.wallet;

import com.pinkkila.api.customers.CustomerId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * The wallet module's API: a coin ledger per customer (ADR 0007). Other modules spend and add coins with
 * {@link #debit} and {@link #credit}.
 * <p>
 * Every change is a new {@link WalletEntry} plus a balance update, in one transaction:
 * <ul>
 *   <li>the version on {@link Wallet} stops two parallel debits from spending the same coins, and the losing one is
 *   retried;</li>
 *   <li>the idempotency key stops a retried or double-clicked request from charging twice.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WalletService {

    static final long SIGNUP_BONUS = 100;

    static final String SIGNUP_BONUS_KEY = "signup-bonus";

    private static final Set<WalletEntryType> DEBIT_TYPES = Set.of(WalletEntryType.PURCHASE, WalletEntryType.ADJUSTMENT);

    private static final Set<WalletEntryType> CREDIT_TYPES = Set.of(WalletEntryType.REFUND, WalletEntryType.ADJUSTMENT);

    private final WalletRepository wallets;

    private final WalletEntryRepository entries;

    /**
     * Opens the customer's wallet with the sign-up bonus, unless it's open already. Called by the
     * {@code CustomerRegistered} listener, and by any wallet request that finds no wallet: the storefront's first
     * request often comes before the listener has run. Whichever comes first opens it, and the other does nothing.
     *
     * @return the wallet's id
     */
    @Transactional
    WalletId openWallet(CustomerId customerId) {
        return loadOrOpen(customerId).getId();
    }

    /**
     * Spends coins. Callers pass a positive amount, and the entry stores it as negative.
     * <p>
     * Repeating a call with the same idempotency key returns the first call's entry and charges nothing. The key is
     * unique per wallet.
     * <p>
     * Runs in its own transaction, and a lost version check is retried in a new one: the retry wraps the
     * transaction. If a caller's transaction is already active, this joins it, and a retry would run in that same
     * transaction, which the failure has already marked for rollback. So call it outside one.
     *
     * @param type      {@code PURCHASE} or {@code ADJUSTMENT}
     * @param reference what the debit is about, e.g. an order id
     * @throws InsufficientCoinsException        if the wallet doesn't have enough coins. Nothing is changed.
     * @throws IdempotencyKeyReusedException     if the key was used for a different amount, type or reference
     * @throws OptimisticLockingFailureException if the wallet kept changing during all the retries
     */
    @Transactional
    @Retryable(includes = OptimisticLockingFailureException.class, maxRetries = 3, delay = 20, jitter = 10,
            multiplier = 2)
    public WalletEntryResponse debit(CustomerId customerId, long amount, WalletEntryType type,
                                     @Nullable String reference, String idempotencyKey) {
        requireValid(amount, type, DEBIT_TYPES, idempotencyKey);
        return record(customerId, -amount, type, reference, idempotencyKey);
    }

    /**
     * Adds coins. The same rules as {@link #debit}, except that it never runs out of coins.
     *
     * @param type {@code REFUND} or {@code ADJUSTMENT}
     */
    @Transactional
    @Retryable(includes = OptimisticLockingFailureException.class, maxRetries = 3, delay = 20, jitter = 10,
            multiplier = 2)
    public WalletEntryResponse credit(CustomerId customerId, long amount, WalletEntryType type,
                                      @Nullable String reference, String idempotencyKey) {
        requireValid(amount, type, CREDIT_TYPES, idempotencyKey);
        return record(customerId, amount, type, reference, idempotencyKey);
    }

    /**
     * The balance and the latest entries, read in one snapshot. With Postgres's default {@code READ COMMITTED},
     * each query would see the commits made before it, so a debit committed between the two reads could show up in
     * one but not the other.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    WalletResponse findWallet(WalletId walletId) {
        Wallet wallet = wallets.findById(walletId).orElseThrow();
        var latest = entries.findTop20ByWalletIdOrderByCreatedAtDescIdDesc(walletId).stream()
                .map(WalletService::toResponse)
                .toList();
        return new WalletResponse(wallet.getBalance(), latest);
    }

    /**
     * The history, newest first.
     *
     * @param pageable only the page number and size are used. A sort is ignored, because the order is fixed.
     */
    @Transactional(readOnly = true)
    Page<WalletEntryResponse> findEntries(WalletId walletId, Pageable pageable) {
        Pageable pageOnly = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return entries.findByWalletIdOrderByCreatedAtDescIdDesc(walletId, pageOnly).map(WalletService::toResponse);
    }

    private WalletEntryResponse record(CustomerId customerId, long signedAmount, WalletEntryType type,
                                       @Nullable String reference, String idempotencyKey) {
        Wallet wallet = loadOrOpen(customerId);

        // 1. A repeated request returns the first one's entry
        var existing = entries.findByWalletIdAndIdempotencyKey(wallet.getId(), idempotencyKey);
        if (existing.isPresent()) {
            if (!existing.get().isSameOperation(signedAmount, type, reference)) {
                throw new IdempotencyKeyReusedException(idempotencyKey);
            }
            return toResponse(existing.get());
        }

        // 2. Check the balance. 3. Save it: the version check fails if another transaction changed the wallet since
        // it was loaded, e.g. a parallel debit, and @Retryable runs the whole method again in a new transaction.
        wallets.save(wallet.apply(signedAmount));

        // 4. Insert the entry. The unique (wallet_id, idempotency_key) is a safety net: a parallel request with the
        // same key fails the version check above first, and its retry finds this entry in step 1.
        WalletEntry entry = entries.save(WalletEntry.create(wallet.getId(), signedAmount, type, reference,
                idempotencyKey));
        log.info("Wallet {}: walletId={}, amount={}, type={}, reference={}",
                signedAmount < 0 ? "debited" : "credited", wallet.getId(), signedAmount, type, reference);
        return toResponse(entry);
    }

    /**
     * Runs in the caller's transaction. The wallet and its bonus entry are inserted together, so a wallet never
     * exists without its bonus.
     */
    private Wallet loadOrOpen(CustomerId customerId) {
        return wallets.findByCustomerId(customerId).orElseGet(() -> {
            WalletId id = WalletId.generate();
            if (wallets.insertIfAbsent(id, customerId, SIGNUP_BONUS)) {
                entries.save(WalletEntry.create(id, SIGNUP_BONUS, WalletEntryType.SIGNUP_BONUS, null,
                        SIGNUP_BONUS_KEY));
                log.info("Wallet opened: customerId={}, bonus={}", customerId, SIGNUP_BONUS);
            }
            // This transaction's wallet, or the one a parallel call inserted first and has committed by now
            return wallets.findByCustomerId(customerId).orElseThrow();
        });
    }

    private static void requireValid(long amount, WalletEntryType type, Set<WalletEntryType> allowedTypes,
                                     String idempotencyKey) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be positive, was " + amount);
        }
        if (!allowedTypes.contains(type)) {
            throw new IllegalArgumentException("Type must be one of " + allowedTypes + ", was " + type);
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("An idempotency key is required");
        }
    }

    private static WalletEntryResponse toResponse(WalletEntry entry) {
        return new WalletEntryResponse(entry.getId(), entry.getAmount(), entry.getType(), entry.getReference(),
                entry.getCreatedAt());
    }

}
