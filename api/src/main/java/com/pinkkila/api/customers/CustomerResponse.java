package com.pinkkila.api.customers;

/**
 * The signed-in customer, as {@code GET /store/me} returns it.
 * <p>
 * Package-private, like the entity: other modules never get the email.
 */
record CustomerResponse(CustomerId id, String email) {
}
