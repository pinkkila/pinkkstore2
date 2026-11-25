package com.pinkkila.api.customers;

import com.jayway.jsonpath.JsonPath;
import com.pinkkila.api.IntegrationTest;
import com.pinkkila.api.shared.security.TestTokens;
import com.pinkkila.api.shared.security.UserId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * From HTTP to the database: just-in-time provisioning as the storefront triggers it.
 */
@IntegrationTest
@DisplayName("GET /store/me from HTTP to the database")
class MeIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Should create the customer on the first request and return the same one afterwards")
    void me_CreatesCustomerOnceAndReturnsItAgain() throws Exception {
        UserId userId = new UserId(UUID.randomUUID());

        String body = mockMvc.perform(get("/store/me").with(TestTokens.customer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(TestTokens.CUSTOMER_EMAIL))
                .andReturn().getResponse().getContentAsString();
        String customerId = JsonPath.read(body, "$.id");

        mockMvc.perform(get("/store/me").with(TestTokens.customer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customerId));
    }

}
