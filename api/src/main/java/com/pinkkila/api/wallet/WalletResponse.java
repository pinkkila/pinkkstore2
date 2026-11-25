package com.pinkkila.api.wallet;

import java.util.List;

/**
 * The signed-in customer's wallet, as {@code GET /store/wallet} returns it. Read in one snapshot, so the balance is
 * always the sum of the whole history, including the entries shown.
 *
 * @param entries the latest 20, newest first
 */
record WalletResponse(long balance, List<WalletEntryResponse> entries) {
}
