package com.pinkkila.api.customers;

import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.uuid.Generators;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.UUID;

/**
 * A customer's id in the api, a UUIDv7. It isn't the auth-server's user id ({@code UserId}, the token's
 * {@code sub}): other modules refer to customers by this id, so they never depend on the identity provider.
 * <p>
 * Stored as {@code uuid} with the converters in {@link CustomersJdbcConverters}.
 */
public record CustomerId(@JsonValue @NonNull UUID value) {

    public CustomerId {
        Objects.requireNonNull(value, "Customer ID cannot be null");
    }

    public static CustomerId generate() {
        return new CustomerId(Generators.timeBasedEpochGenerator().generate());
    }

    public static CustomerId fromString(String value) {
        return new CustomerId(UUID.fromString(value));
    }

    @Override
    public @NonNull String toString() {
        return value.toString();
    }

}
