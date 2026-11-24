package com.pinkkila.api.catalog;

import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.uuid.Generators;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.UUID;

/**
 * A product's id, a UUIDv7. Public, because other modules refer to products by id, e.g. orders later.
 * <p>
 * Stored as {@code uuid} with the converters in {@link CatalogJdbcConverters}.
 */
public record ProductId(@JsonValue @NonNull UUID value) {

    public ProductId {
        Objects.requireNonNull(value, "Product ID cannot be null");
    }

    public static ProductId generate() {
        return new ProductId(Generators.timeBasedEpochGenerator().generate());
    }

    public static ProductId fromString(String value) {
        return new ProductId(UUID.fromString(value));
    }

    @Override
    public @NonNull String toString() {
        return value.toString();
    }

}
