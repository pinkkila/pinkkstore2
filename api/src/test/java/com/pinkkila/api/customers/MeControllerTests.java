package com.pinkkila.api.customers;

import com.pinkkila.api.shared.security.SecurityConfig;
import com.pinkkila.api.shared.security.TestTokens;
import com.pinkkila.api.shared.security.UserId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code GET /store/me} and {@link CurrentCustomer @CurrentCustomer}, with the service mocked.
 */
@WebMvcTest(MeController.class)
@Import(SecurityConfig.class)
@DisplayName("GET /store/me")
class MeControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerService customerService;

    @Test
    @DisplayName("Should provision the customer from the token's sub and email, and return its id and email")
    void customer_ReturnsProfile() throws Exception {
        UserId userId = new UserId(UUID.randomUUID());
        CustomerId customerId = CustomerId.generate();
        given(customerService.getOrCreate(userId, TestTokens.CUSTOMER_EMAIL)).willReturn(customerId);
        given(customerService.findCustomer(customerId))
                .willReturn(new CustomerResponse(customerId, TestTokens.CUSTOMER_EMAIL));

        mockMvc.perform(get("/store/me").with(TestTokens.customer(userId)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$.id").value(customerId.toString()))
                .andExpect(jsonPath("$.email").value(TestTokens.CUSTOMER_EMAIL));
    }

    @Test
    @DisplayName("Should return 401 Problem Details for a token without an email claim, without creating a customer")
    void tokenWithoutEmail_Returns401() throws Exception {
        UserId userId = new UserId(UUID.randomUUID());

        mockMvc.perform(get("/store/me")
                        .with(TestTokens.token(userId, TestTokens.STORE_SCOPES, List.of("CUSTOMER"), null)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_token\"")));

        verifyNoInteractions(customerService);
    }

}
