package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.TestAccounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@DisplayName("OpenID Connect RP-Initiated Logout")
class OidcLogoutTests {

    private static final String STORE_WEB_URI = "http://localhost:3000";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestAccounts testAccounts;

    private AuthorizationCodeFlow.Tokens tokens;

    @BeforeEach
    void obtainTokens() throws Exception {
        this.tokens = new AuthorizationCodeFlow(this.mockMvc).obtainTokens(this.testAccounts.customer());
    }

    @Test
    @DisplayName("Should end the login session and redirect to the store, so the next login asks for the password")
    void logout_EndsLoginSessionAndRedirectsToStore() throws Exception {
        this.mockMvc.perform(logoutRequest(STORE_WEB_URI))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(STORE_WEB_URI));

        assertThat(this.tokens.session().isInvalid()).isTrue();
    }

    @Test
    @DisplayName("Should answer 400 and keep the session when the post-logout redirect URI isn't registered")
    void unregisteredPostLogoutRedirectUri_Returns400() throws Exception {
        this.mockMvc.perform(logoutRequest("https://attacker.example"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        assertThat(this.tokens.session().isInvalid()).isFalse();
    }

    private MockHttpServletRequestBuilder logoutRequest(String postLogoutRedirectUri) {
        return get("/connect/logout")
                .queryParam("id_token_hint", this.tokens.idToken())
                .queryParam("post_logout_redirect_uri", postLogoutRedirectUri)
                .session(this.tokens.session());
    }

}
