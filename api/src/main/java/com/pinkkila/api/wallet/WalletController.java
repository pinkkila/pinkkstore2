package com.pinkkila.api.wallet;

import com.pinkkila.api.customers.CurrentCustomer;
import com.pinkkila.api.customers.CustomerId;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in customer's wallet. Both endpoints open the wallet first if it doesn't exist yet. The storefront
 * calls {@code /store/me} and {@code /store/wallet} at the same time right after sign-in, so the wallet request often
 * arrives before the {@code CustomerRegistered} listener has run (ADR 0007).
 */
@RestController
@RequestMapping("/store/wallet")
@RequiredArgsConstructor
class WalletController {

    private final WalletService walletService;

    /**
     * {@code { balance, entries }}, with the latest 20 entries, newest first.
     */
    @GetMapping
    WalletResponse wallet(@CurrentCustomer CustomerId customerId) {
        WalletId walletId = walletService.openWallet(customerId);
        return walletService.findWallet(walletId);
    }

    /**
     * The whole history, newest first: {@code ?page=&size=}, as for products.
     */
    @GetMapping("/entries")
    Page<WalletEntryResponse> entries(@CurrentCustomer CustomerId customerId, Pageable pageable) {
        WalletId walletId = walletService.openWallet(customerId);
        return walletService.findEntries(walletId, pageable);
    }

}
