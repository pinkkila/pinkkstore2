package com.pinkkila.api.wallet;

import com.pinkkila.api.RepositoryTest;
import com.pinkkila.api.customers.CustomerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The wallet's repositories: the insert-once query, the version check, insert-only entries and the history order.
 */
@RepositoryTest
@DisplayName("Wallet repositories")
class WalletRepositoryTests {

    @Autowired
    private WalletRepository wallets;

    @Autowired
    private WalletEntryRepository entries;

    @Test
    @DisplayName("Should insert a wallet only once per customer")
    void insertIfAbsent_InsertsOncePerCustomer() {
        CustomerId customerId = CustomerId.generate();
        WalletId firstId = WalletId.generate();

        assertThat(wallets.insertIfAbsent(firstId, customerId, 100)).isTrue();
        assertThat(wallets.insertIfAbsent(WalletId.generate(), customerId, 100)).isFalse();

        Wallet found = wallets.findByCustomerId(customerId).orElseThrow();
        assertThat(found.getId()).isEqualTo(firstId);
        assertThat(found.getBalance()).isEqualTo(100);
        assertThat(found.getVersion()).isZero();
    }

    @Test
    @DisplayName("Should refuse to save a wallet that changed since it was loaded")
    void save_StaleVersion_Fails() {
        Wallet loaded = openWallet();
        wallets.save(loaded.apply(-30));

        // The same loaded state again, as a parallel request would have it
        assertThatThrownBy(() -> wallets.save(loaded.apply(-80)))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(wallets.findById(loaded.getId()).orElseThrow().getBalance()).isEqualTo(70);
    }

    @Test
    @DisplayName("Should never overwrite an entry: saving it again fails")
    void saveEntry_Twice_FailsInsteadOfUpdating() {
        Wallet wallet = openWallet();
        WalletEntry entry = WalletEntry.create(wallet.getId(), -30, WalletEntryType.PURCHASE, "order-1", "order-1");
        entries.save(entry);

        assertThatThrownBy(() -> entries.save(entry)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Should list the history newest first, with the id as the tiebreak, and page it")
    void history_NewestFirstThenById() {
        Wallet wallet = openWallet();
        Instant earlier = Instant.parse("2026-11-25T10:00:00Z");
        Instant later = Instant.parse("2026-11-25T11:00:00Z");
        WalletEntryId smallerId = new WalletEntryId(UUID.fromString("00000000-0000-7000-8000-000000000001"));
        WalletEntryId largerId = new WalletEntryId(UUID.fromString("00000000-0000-7000-8000-000000000002"));
        entries.save(entry(new WalletEntryId(UUID.randomUUID()), wallet, earlier, "a"));
        entries.save(entry(smallerId, wallet, later, "b"));
        entries.save(entry(largerId, wallet, later, "c"));

        Page<WalletEntry> page = entries.findByWalletIdOrderByCreatedAtDescIdDesc(wallet.getId(), PageRequest.of(0, 2));

        assertThat(page.getContent()).extracting(WalletEntry::getId).containsExactly(largerId, smallerId);
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    @DisplayName("Should return only the latest 20 entries")
    void latest_ReturnsTwenty() {
        Wallet wallet = openWallet();
        Instant start = Instant.parse("2026-11-25T10:00:00Z");
        IntStream.range(0, 21).forEach(i ->
                entries.save(entry(WalletEntryId.generate(), wallet, start.plusSeconds(i), "key-" + i)));

        List<WalletEntry> latest = entries.findTop20ByWalletIdOrderByCreatedAtDescIdDesc(wallet.getId());

        assertThat(latest).hasSize(20);
        assertThat(latest.getFirst().getIdempotencyKey()).isEqualTo("key-20");
        assertThat(latest.getLast().getIdempotencyKey()).isEqualTo("key-1");
    }

    private Wallet openWallet() {
        CustomerId customerId = CustomerId.generate();
        wallets.insertIfAbsent(WalletId.generate(), customerId, 100);
        return wallets.findByCustomerId(customerId).orElseThrow();
    }

    private static WalletEntry entry(WalletEntryId id, Wallet wallet, Instant createdAt, String idempotencyKey) {
        return new WalletEntry(id, wallet.getId(), -1, WalletEntryType.PURCHASE, null, idempotencyKey, createdAt);
    }

}
