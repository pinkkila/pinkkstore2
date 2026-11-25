package com.pinkkila.api.wallet;

/**
 * Why coins were added or spent. Stored as text, with a check constraint in {@code wallet_entry}.
 */
public enum WalletEntryType {

    /** The coins every new wallet starts with. Only {@code WalletService} creates it, when it opens a wallet. */
    SIGNUP_BONUS,

    /** Coins spent on an order (a debit). */
    PURCHASE,

    /** Coins given back for an order (a credit). */
    REFUND,

    /** A correction by an employee in the CRM, in either direction. */
    ADJUSTMENT

}
