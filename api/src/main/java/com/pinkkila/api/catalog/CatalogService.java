package com.pinkkila.api.catalog;

import com.pinkkila.api.shared.web.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The catalog module's API: the products the store shows. Only active products are visible.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogService {

    private final ProductRepository products;

    /**
     * Active products, sorted by name.
     *
     * @param pageable only the page number and size are used. A sort is ignored, because the order is fixed.
     */
    public Page<ProductResponse> findActiveProducts(Pageable pageable) {
        Pageable pageOnly = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return products.findByActiveTrueOrderByNameAscIdAsc(pageOnly).map(CatalogService::toResponse);
    }

    /**
     * @throws NotFoundException if no product has this id, or it's inactive. The store can't tell the two apart.
     */
    public ProductResponse findActiveProduct(ProductId id) {
        return products.findByIdAndActiveTrue(id)
                .map(CatalogService::toResponse)
                .orElseThrow(() -> new NotFoundException("Product " + id + " was not found."));
    }

    private static ProductResponse toResponse(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getPriceCoins(), product.getImageUrl());
    }

}
