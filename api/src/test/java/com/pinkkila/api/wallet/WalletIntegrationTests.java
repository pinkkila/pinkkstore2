package com.pinkkila.api.wallet;

import com.jayway.jsonpath.JsonPath;
import com.pinkkila.api.IntegrationTest;
import com.pinkkila.api.customers.CustomerId;
import com.pinkkila.api.shared.security.TestTokens;
import com.pinkkila.api.shared.security.UserId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * From HTTP to the database, with the customers and wallet modules both running: the sign-up bonus arrives however
 * the storefront's first requests and the {@code CustomerRegistered} listener are ordered.
 */
@IntegrationTest
@DisplayName("Wallet from HTTP to the database")
class WalletIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WalletRepository wallets;

    @Autowired
    private JdbcClient jdbc;

    /**
     * Every new customer's {@code CustomerRegistered} listener runs asynchronously, often after the test's requests.
     * A completed publication is deleted, so waiting for none to be left checks that the listener succeeded, also
     * when a request had opened the wallet first, and stops it from running on after the test.
     */
    @AfterEach
    void customerRegisteredListenersHaveSucceeded() {
        await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
                        SELECT count(*) FROM event_publication
                        WHERE event_type = 'com.pinkkila.api.customers.CustomerRegistered'
                        """)
                .query(Long.class)
                .single() == 0);
    }

    @Test
    @DisplayName("Should show the sign-up bonus when the wallet is the customer's very first request")
    void wallet_AsFirstRequest_ShowsBonus() throws Exception {
        // This request creates the customer too, so the listener runs while, or after, the request opens the wallet
        mockMvc.perform(get("/store/wallet").with(TestTokens.customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100))
                .andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.entries[0].type").value("SIGNUP_BONUS"))
                .andExpect(jsonPath("$.entries[0].amount").value(100));
    }

    @Test
    @DisplayName("Should open the wallet from the sign-up event, with one bonus")
    void me_ThenListener_OpensWallet() throws Exception {
        UserId userId = new UserId(UUID.randomUUID());
        String me = mockMvc.perform(get("/store/me").with(TestTokens.customer(userId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        CustomerId customerId = CustomerId.fromString(JsonPath.read(me, "$.id"));

        // Only the listener opens it here: no wallet request has been made yet
        await().atMost(Duration.ofSeconds(10)).until(() -> wallets.findByCustomerId(customerId).isPresent());

        mockMvc.perform(get("/store/wallet").with(TestTokens.customer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100))
                .andExpect(jsonPath("$.entries.length()").value(1));
    }

    @Test
    @DisplayName("Should page the history")
    void entries_ReturnsPage() throws Exception {
        mockMvc.perform(get("/store/wallet/entries").param("size", "5").with(TestTokens.customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("SIGNUP_BONUS"))
                .andExpect(jsonPath("$.page.size").value(5))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

}
