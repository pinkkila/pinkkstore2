package com.pinkkila.api.wallet;

import com.pinkkila.api.customers.CustomerRegistered;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Opens a new customer's wallet with the sign-up bonus.
 * <p>
 * {@link ApplicationModuleListener @ApplicationModuleListener} runs after the customer's transaction commits,
 * asynchronously, in its own transaction, and a failure is retried from the event publication registry (ADR 0006).
 * It's a separate class from {@link WalletService} because the annotation makes the method {@code @Async}: the
 * wallet requests call {@code openWallet} directly and need it to finish before they read the wallet.
 */
@Component
@RequiredArgsConstructor
class WalletOpeningListener {

    private final WalletService walletService;

    /**
     * Idempotent: if the customer's first wallet request has already opened the wallet, or the event is delivered
     * again, nothing happens.
     */
    @ApplicationModuleListener
    void on(CustomerRegistered event) {
        walletService.openWallet(event.customerId());
    }

}
