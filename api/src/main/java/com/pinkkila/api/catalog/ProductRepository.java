package com.pinkkila.api.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

interface ProductRepository extends CrudRepository<Product, ProductId> {

    /**
     * Active products by name, with the id as the tiebreak. The order must be total: without it, Postgres may return
     * rows in a different order for each page, so a product could show up on two pages or on none.
     *
     * @param pageable the page number and size, without a sort
     */
    Page<Product> findByActiveTrueOrderByNameAscIdAsc(Pageable pageable);

    Optional<Product> findByIdAndActiveTrue(ProductId id);

}
