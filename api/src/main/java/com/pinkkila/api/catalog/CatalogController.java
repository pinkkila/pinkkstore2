package com.pinkkila.api.catalog;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * The store's product endpoints. They're public: {@code SecurityConfig} permits {@code GET /store/products/**}
 * without a token.
 */
@RestController
@RequestMapping("/store/products")
@RequiredArgsConstructor
class CatalogController {

    private final CatalogService catalogService;

    /**
     * {@code ?page=&size=}, with page numbers starting at 0. The size defaults to 20 and is capped at 100
     * ({@code spring.data.web.pageable}). The JSON is {@code { content, page: { size, number, totalElements,
     * totalPages } }}.
     */
    @GetMapping
    Page<ProductResponse> products(Pageable pageable) {
        return catalogService.findActiveProducts(pageable);
    }

    /**
     * A malformed id answers 400 and an unknown or inactive one 404, both as Problem Details.
     */
    @GetMapping("/{id}")
    ProductResponse product(@PathVariable UUID id) {
        return catalogService.findActiveProduct(new ProductId(id));
    }

}
