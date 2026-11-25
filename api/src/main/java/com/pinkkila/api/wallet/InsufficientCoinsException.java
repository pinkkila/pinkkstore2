package com.pinkkila.api.wallet;

import lombok.Getter;

/**
 * A debit needs more coins than the wallet has. Nothing is changed. Step 7 maps it to the
 * {@code insufficient-coins} Problem Details type, with {@code balance} and {@code required} as extension members.
 */
@Getter
public class InsufficientCoinsException extends RuntimeException {

    private final long balance;

    private final long required;

    public InsufficientCoinsException(long balance, long required) {
        super("The wallet has " + balance + " coins, but " + required + " are required.");
        this.balance = balance;
        this.required = required;
    }

}
