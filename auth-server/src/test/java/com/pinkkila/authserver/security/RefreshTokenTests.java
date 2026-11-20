package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.TestAccounts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@DisplayName("Refresh token")
class RefreshTokenTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestAccounts testAccounts;

    @Test
    @DisplayName("Should return a new access token and the same refresh token, so the refresh token's expiry doesn't move")
    void refresh_ReturnsNewAccessTokenAndSameRefreshToken() throws Exception {
        AuthorizationCodeFlow flow = new AuthorizationCodeFlow(this.mockMvc);
        AuthorizationCodeFlow.Tokens tokens = flow.obtainTokens(this.testAccounts.customer());

        this.mockMvc.perform(flow.refreshRequest(tokens.refreshToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").value(not(tokens.accessToken())))
                .andExpect(jsonPath("$.refresh_token").value(tokens.refreshToken()));
    }

    @Test
    @DisplayName("Should reject a refresh with invalid_grant after the account has been disabled")
    void refresh_DisabledAccount_ReturnsInvalidGrant() throws Exception {
        AuthorizationCodeFlow flow = new AuthorizationCodeFlow(this.mockMvc);
        AuthorizationCodeFlow.Tokens tokens = flow.obtainTokens(this.testAccounts.customer());
        this.testAccounts.disable(tokens.account());

        this.mockMvc.perform(flow.refreshRequest(tokens.refreshToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_grant"));
    }

}
