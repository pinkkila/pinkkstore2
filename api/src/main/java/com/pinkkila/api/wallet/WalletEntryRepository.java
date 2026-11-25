package com.pinkkila.api.wallet;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/**
 * The ledger's repository. It extends {@link Repository}, not {@code CrudRepository}, so it has no update or
 * delete methods: entries are append-only.
 */
interface WalletEntryRepository extends Repository<WalletEntry, WalletEntryId> {

    /**
     * Always inserts ({@link WalletEntry#isNew()}).
     */
    WalletEntry save(WalletEntry entry);

    Optional<WalletEntry> findByWalletIdAndIdempotencyKey(WalletId walletId, String idempotencyKey);

    /**
     * The latest 20 entries, newest first. The id is the tiebreak, so the order is total.
     */
    List<WalletEntry> findTop20ByWalletIdOrderByCreatedAtDescIdDesc(WalletId walletId);

    /**
     * @param pageable the page number and size, without a sort
     */
    Page<WalletEntry> findByWalletIdOrderByCreatedAtDescIdDesc(WalletId walletId, Pageable pageable);

}
