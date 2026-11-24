package com.pinkkila.api.catalog;

/**
 * A product as the store shows it.
 *
 * @param imageUrl a path in the storefront, e.g. {@code /products/ceramic-mug.webp}
 */
public record ProductResponse(ProductId id, String name, String description, long priceCoins, String imageUrl) {
}
