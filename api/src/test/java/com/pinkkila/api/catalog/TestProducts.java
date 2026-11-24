package com.pinkkila.api.catalog;

import java.time.Instant;

/**
 * Unsaved products for tests. Nothing in the api creates products yet (that comes with the CRM), so tests use the
 * entity's constructor.
 */
final class TestProducts {

    private TestProducts() {
    }

    static Product active(String name) {
        return product(ProductId.generate(), name, true);
    }

    static Product inactive(String name) {
        return product(ProductId.generate(), name, false);
    }

    static Product product(ProductId id, String name, boolean active) {
        return new Product(id, name, "A product for tests.", 10, "/products/test.webp", active, Instant.now(), null);
    }

}
