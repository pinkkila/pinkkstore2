package com.pinkkila.api.catalog;

import com.pinkkila.api.TestcontainersConfiguration;
import com.pinkkila.api.shared.jdbc.JdbcConversionConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code @DataJdbcTest} doesn't scan configuration classes or components, so the typed id converters are imported.
 */
@DataJdbcTest
@Import({TestcontainersConfiguration.class, JdbcConversionConfig.class, CatalogJdbcConverters.class})
@DisplayName("Product repository")
class ProductRepositoryTests {

    @Autowired
    private ProductRepository repository;

    @BeforeEach
    void startWithEmptyCatalog() {
        // V3 inserts the initial catalog. Each test runs in a transaction that's rolled back afterwards, which
        // brings those products back, so the tests here can count and order rows.
        repository.deleteAll();
    }

    @Test
    @DisplayName("Should save a product and load it by its typed id")
    void save_Product_CanBeFoundById() {
        Product saved = repository.save(TestProducts.active("Ceramic Mug"));

        Product found = repository.findById(saved.getId()).orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getName()).isEqualTo("Ceramic Mug");
        assertThat(found.getDescription()).isEqualTo("A product for tests.");
        assertThat(found.getPriceCoins()).isEqualTo(10);
        assertThat(found.getImageUrl()).isEqualTo("/products/test.webp");
        assertThat(found.isActive()).isTrue();
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getVersion()).isNotNull();
    }

    @Test
    @DisplayName("Should find only active products, in the list and by id")
    void find_InactiveProduct_IsNotFound() {
        Product active = repository.save(TestProducts.active("Active"));
        Product inactive = repository.save(TestProducts.inactive("Inactive"));

        Page<Product> page = repository.findByActiveTrueOrderByNameAscIdAsc(PageRequest.of(0, 10));

        assertThat(page.getContent()).extracting(Product::getId).containsExactly(active.getId());
        assertThat(repository.findByIdAndActiveTrue(active.getId())).isPresent();
        assertThat(repository.findByIdAndActiveTrue(inactive.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should sort by name, with the id as the tiebreak")
    void findActive_SortsByNameThenId() {
        ProductId smallerId = new ProductId(UUID.fromString("00000000-0000-7000-8000-000000000001"));
        ProductId largerId = new ProductId(UUID.fromString("00000000-0000-7000-8000-000000000002"));
        // Saved out of order, so the result can't come from the insertion order
        repository.save(TestProducts.product(largerId, "Cherry", true));
        repository.save(TestProducts.active("Banana"));
        repository.save(TestProducts.product(smallerId, "Cherry", true));
        repository.save(TestProducts.active("Apple"));

        Page<Product> page = repository.findByActiveTrueOrderByNameAscIdAsc(PageRequest.of(0, 10));

        assertThat(page.getContent()).extracting(Product::getName)
                .containsExactly("Apple", "Banana", "Cherry", "Cherry");
        assertThat(page.getContent().get(2).getId()).isEqualTo(smallerId);
        assertThat(page.getContent().get(3).getId()).isEqualTo(largerId);
    }

    @Test
    @DisplayName("Should return the requested page and the totals")
    void findActive_ReturnsRequestedPage() {
        for (String name : new String[]{"A", "B", "C", "D", "E"}) {
            repository.save(TestProducts.active(name));
        }

        Page<Product> page = repository.findByActiveTrueOrderByNameAscIdAsc(PageRequest.of(1, 2));

        assertThat(page.getContent()).extracting(Product::getName).containsExactly("C", "D");
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

}
