package com.pinkkila.api.catalog;

import com.pinkkila.api.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * From HTTP to the database, with the initial catalog that V3 inserts.
 * <p>
 * The database is shared with the other integration tests, and nothing is rolled back. So the products saved here
 * have names that sort after the first initial products, and nothing counts rows exactly.
 */
@IntegrationTest
@DisplayName("Catalog from HTTP to the database")
class CatalogIntegrationTests {

    // The first initial product (V3__insert_initial_catalog.sql)
    private static final String CERAMIC_MUG_ID = "01a20ada-2c00-7f59-bda7-fb17062697e1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository repository;

    @Test
    @DisplayName("Should list the initial catalog by name, whatever sort the client asks for")
    void products_SortedByNameIgnoringRequestedSort() throws Exception {
        // By price, the third product would be the Hooded Sweatshirt (120 coins)
        mockMvc.perform(get("/store/products").param("size", "3").param("sort", "priceCoins,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name")
                        .value(contains("Bluetooth Speaker", "Canvas Backpack", "Canvas Tote Bag")))
                .andExpect(jsonPath("$.page.size").value(3))
                .andExpect(jsonPath("$.page.totalElements").value(greaterThanOrEqualTo(12)));
    }

    @Test
    @DisplayName("Should return an initial product by its fixed id")
    void product_InitialCatalog_ReturnsProduct() throws Exception {
        mockMvc.perform(get("/store/products/{id}", CERAMIC_MUG_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(CERAMIC_MUG_ID))
                .andExpect(jsonPath("$.name").value("Ceramic Mug"))
                .andExpect(jsonPath("$.priceCoins").value(25))
                .andExpect(jsonPath("$.imageUrl").value("/products/ceramic-mug.webp"));
    }

    @Test
    @DisplayName("Should return 404 Problem Details for an inactive product")
    void product_Inactive_Returns404Problem() throws Exception {
        Product inactive = repository.save(TestProducts.inactive("Test Discontinued Lamp"));

        mockMvc.perform(get("/store/products/{id}", inactive.getId()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Product " + inactive.getId() + " was not found."));
    }

}
