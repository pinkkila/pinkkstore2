package com.pinkkila.api.customers;

/**
 * A customer was created, the first time the api saw the user's token (ADR 0010). The wallet module reacts by
 * opening the customer's wallet with the sign-up bonus.
 * <p>
 * Published in the same transaction as the insert, so it's stored in the event publication registry only if the
 * customer is (ADR 0006). It carries only the id: the email stays in this module.
 */
public record CustomerRegistered(CustomerId customerId) {
}
