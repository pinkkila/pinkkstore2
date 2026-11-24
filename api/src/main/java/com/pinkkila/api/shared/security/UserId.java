package com.pinkkila.api.shared.security;

import com.fasterxml.jackson.annotation.JsonValue;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.UUID;

/**
 * The user's id from the auth-server: the access token's {@code sub} claim, a UUIDv7 that never changes (ADR 0002).
 * <p>
 * Unlike auth-server's {@code UserId}, it has no {@code generate()}: the api never creates user ids.
 */
public record UserId(@JsonValue @NonNull UUID value) {

    public UserId {
        Objects.requireNonNull(value, "User ID cannot be null");
    }

    public static UserId fromString(String value) {
        return new UserId(UUID.fromString(value));
    }

    @Override
    public @NonNull String toString() {
        return value.toString();
    }

}
