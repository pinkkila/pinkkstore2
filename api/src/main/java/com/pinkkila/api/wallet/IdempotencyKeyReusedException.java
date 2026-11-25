package com.pinkkila.api.wallet;

/**
 * An idempotency key came back with a different amount, type or reference than the entry it already created.
 * Nothing is changed.
 * <p>
 * Returning the earlier result instead would hide a bug in the caller, e.g. two different orders deriving the same
 * key. Payment APIs reject this case the same way.
 */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException(String idempotencyKey) {
        super("The idempotency key '" + idempotencyKey + "' was already used for a different operation.");
    }

}
