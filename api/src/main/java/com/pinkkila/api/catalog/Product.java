package com.pinkkila.api.catalog;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.InsertOnlyProperty;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.Objects;

/**
 * A product in the catalog. Only active products are shown in the store.
 * <p>
 * Package-private: other modules use {@link CatalogService} and {@link ProductResponse}, never the entity.
 * <p>
 * Instances are immutable. A {@code null} version means the product hasn't been saved yet, so {@code save()} inserts
 * it. After that, the version gives optimistic locking, for when employees edit products in the CRM.
 */
@Getter
@Table("product")
class Product {

    @Id
    private final ProductId id;

    private final String name;

    private final String description;

    private final long priceCoins;

    private final String imageUrl;

    private final boolean active;

    @InsertOnlyProperty
    private final Instant createdAt;

    @Version
    private final @Nullable Long version;

    @PersistenceCreator
    Product(ProductId id, String name, String description, long priceCoins, String imageUrl, boolean active,
            Instant createdAt, @Nullable Long version) {
        if (priceCoins <= 0) {
            throw new IllegalArgumentException("Price must be positive, was " + priceCoins);
        }
        this.id = Objects.requireNonNull(id);
        this.name = Objects.requireNonNull(name);
        this.description = Objects.requireNonNull(description);
        this.priceCoins = priceCoins;
        this.imageUrl = Objects.requireNonNull(imageUrl);
        this.active = active;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.version = version;
    }

    /**
     * Used by Spring Data JDBC to set the new version after a save.
     */
    Product withVersion(Long version) {
        return new Product(id, name, description, priceCoins, imageUrl, active, createdAt, version);
    }

}
