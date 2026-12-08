package com.pinkkila.api.catalog;

import com.pinkkila.api.shared.security.SecurityConfig;
import com.pinkkila.api.shared.web.NotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The HTTP contract of the product endpoints, with the service mocked. All requests are anonymous, as the
 * storefront's are.
 */
@WebMvcTest(CatalogController.class)
@Import(SecurityConfig.class)
@DisplayName("Catalog endpoints")
class CatalogControllerTests {

    private static final ProductResponse MUG = new ProductResponse(ProductId.generate(), "Ceramic Mug",
            "A stoneware mug.", 25, "/products/ceramic-mug.webp");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CatalogService catalogService;

    @Nested
    @DisplayName("GET /store/products")
    class Products {

        @Test
        @DisplayName("Should return a page of products in the via_dto shape without a token")
        void anonymous_ReturnsPage() throws Exception {
            given(catalogService.findActiveProducts(any()))
                    .willReturn(new PageImpl<>(List.of(MUG), PageRequest.of(0, 20), 1));

            mockMvc.perform(get("/store/products"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.content.length()").value(1))
                    .andExpect(jsonPath("$.content[0].id").value(MUG.id().toString()))
                    .andExpect(jsonPath("$.content[0].name").value("Ceramic Mug"))
                    .andExpect(jsonPath("$.content[0].description").value("A stoneware mug."))
                    .andExpect(jsonPath("$.content[0].priceCoins").value(25))
                    .andExpect(jsonPath("$.content[0].imageUrl").value("/products/ceramic-mug.webp"))
                    .andExpect(jsonPath("$.page.size").value(20))
                    .andExpect(jsonPath("$.page.number").value(0))
                    .andExpect(jsonPath("$.page.totalElements").value(1))
                    .andExpect(jsonPath("$.page.totalPages").value(1))
                    // PageImpl's own fields, which the default "direct" mode would write
                    .andExpect(jsonPath("$.pageable").doesNotExist())
                    .andExpect(jsonPath("$.totalElements").doesNotExist());
        }

        @Test
        @DisplayName("Should pass the requested page and size to the service")
        void pageAndSize_ArePassedOn() throws Exception {
            given(catalogService.findActiveProducts(any())).willReturn(new PageImpl<>(List.of()));

            mockMvc.perform(get("/store/products").param("page", "2").param("size", "24"))
                    .andExpect(status().isOk());

            Pageable pageable = capturePageable();
            assertThat(pageable.getPageNumber()).isEqualTo(2);
            assertThat(pageable.getPageSize()).isEqualTo(24);
        }

        @Test
        @DisplayName("Should default to 20 products and cap the size at 100")
        void size_DefaultsTo20AndIsCappedAt100() throws Exception {
            given(catalogService.findActiveProducts(any())).willReturn(new PageImpl<>(List.of()));

            mockMvc.perform(get("/store/products")).andExpect(status().isOk());
            assertThat(capturePageable().getPageSize()).isEqualTo(20);

            mockMvc.perform(get("/store/products").param("size", "1000")).andExpect(status().isOk());
            assertThat(capturePageable().getPageSize()).isEqualTo(100);
        }

        private Pageable capturePageable() {
            ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
            verify(catalogService, atLeastOnce()).findActiveProducts(captor.capture());
            return captor.getValue();
        }

    }

    @Nested
    @DisplayName("GET /store/products/{id}")
    class SingleProduct {

        @Test
        @DisplayName("Should return the product without a token")
        void anonymous_ReturnsProduct() throws Exception {
            given(catalogService.findActiveProduct(MUG.id())).willReturn(MUG);

            mockMvc.perform(get("/store/products/{id}", MUG.id()))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.id").value(MUG.id().toString()))
                    .andExpect(jsonPath("$.name").value("Ceramic Mug"))
                    .andExpect(jsonPath("$.priceCoins").value(25));
        }

        @Test
        @DisplayName("Should return 404 Problem Details for an unknown or inactive product")
        void unknownId_Returns404Problem() throws Exception {
            ProductId unknown = ProductId.generate();
            given(catalogService.findActiveProduct(unknown))
                    .willThrow(new NotFoundException("Product " + unknown + " was not found."));

            mockMvc.perform(get("/store/products/{id}", unknown))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    // No type means "about:blank" (RFC 9457) until Step 7 adds the problem types
                    .andExpect(jsonPath("$.type").doesNotExist())
                    .andExpect(jsonPath("$.title").value("Not Found"))
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.detail").value("Product " + unknown + " was not found."))
                    .andExpect(jsonPath("$.instance").value("/store/products/" + unknown));
        }

        @Test
        @DisplayName("Should return invalid-request for a malformed id, without calling the service")
        void malformedId_Returns400Problem() throws Exception {
            mockMvc.perform(get("/store/products/not-a-uuid"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type")
                            .value("https://github.com/pinkkila/pinkkstore2/blob/main/docs/problem-types.md#invalid-request"))
                    .andExpect(jsonPath("$.title").value("Invalid request"))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.instance").value("/store/products/not-a-uuid"))
                    .andExpect(jsonPath("$.errors[0].field").value("id"))
                    .andExpect(jsonPath("$.errors[0].message").value("Invalid value"));

            verifyNoInteractions(catalogService);
        }

    }

}
