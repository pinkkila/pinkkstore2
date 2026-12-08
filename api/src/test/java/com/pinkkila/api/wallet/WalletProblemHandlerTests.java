package com.pinkkila.api.wallet;

import com.pinkkila.api.shared.security.SecurityConfig;
import com.pinkkila.api.shared.security.TestTokens;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The wallet's problem types. Nothing calls the wallet over HTTP until purchases arrive, so a test-only controller
 * throws the exceptions, as an order endpoint would.
 */
@WebMvcTest(WalletProblemHandlerTests.WalletProbeController.class)
@Import({SecurityConfig.class, WalletProblemHandlerTests.WalletProbeController.class})
@DisplayName("Wallet problem types")
class WalletProblemHandlerTests {

    private static final String TYPES = "https://github.com/pinkkila/pinkkstore2/blob/main/docs/problem-types.md#";

    @TestComponent
    @RestController
    static class WalletProbeController {

        @GetMapping("/store/wallet-probe/insufficient-coins")
        String insufficientCoins() {
            throw new InsufficientCoinsException(20, 80);
        }

        @GetMapping("/store/wallet-probe/idempotency-key-reused")
        String idempotencyKeyReused() {
            throw new IdempotencyKeyReusedException("order-1");
        }

    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Should return insufficient-coins with the balance and the coins required")
    void insufficientCoins_Returns422WithBalance() throws Exception {
        mockMvc.perform(get("/store/wallet-probe/insufficient-coins").with(TestTokens.customer()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(TYPES + "insufficient-coins"))
                .andExpect(jsonPath("$.title").value("Insufficient coins"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("The wallet has 20 coins, but 80 are required."))
                .andExpect(jsonPath("$.instance").value("/store/wallet-probe/insufficient-coins"))
                .andExpect(jsonPath("$.balance").value(20))
                .andExpect(jsonPath("$.required").value(80));
    }

    @Test
    @DisplayName("Should return idempotency-key-reused for a key used with other values")
    void idempotencyKeyReused_Returns422() throws Exception {
        mockMvc.perform(get("/store/wallet-probe/idempotency-key-reused").with(TestTokens.customer()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(TYPES + "idempotency-key-reused"))
                .andExpect(jsonPath("$.title").value("Idempotency key reused"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail")
                        .value("The idempotency key 'order-1' was already used for a different operation."));
    }

}
