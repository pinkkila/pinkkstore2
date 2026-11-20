package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.pinkkila.authserver.security.AuthorizationCodeFlow.REDIRECT_URI;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@DisplayName("Authorization server endpoints")
class AuthorizationServerEndpointsTests {

    private static final String ISSUER = "http://localhost:9000";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Should send a browser that isn't signed in from the authorization endpoint to the login page")
    void authorize_NotSignedIn_RedirectsToLogin() throws Exception {
        this.mockMvc.perform(new AuthorizationCodeFlow(this.mockMvc)
                        .authorizationRequest(AuthorizationCodeFlow.Pkce.generate(), REDIRECT_URI)
                        .accept(MediaType.TEXT_HTML))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("Should publish OpenID Connect discovery metadata with the configured issuer")
    void discovery_HasConfiguredIssuerAndEndpoints() throws Exception {
        this.mockMvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value(ISSUER))
                .andExpect(jsonPath("$.authorization_endpoint").value(ISSUER + "/oauth2/authorize"))
                .andExpect(jsonPath("$.token_endpoint").value(ISSUER + "/oauth2/token"))
                .andExpect(jsonPath("$.jwks_uri").value(ISSUER + "/oauth2/jwks"))
                .andExpect(jsonPath("$.end_session_endpoint").value(ISSUER + "/connect/logout"));
    }

    @Test
    @DisplayName("Should publish every configured signing key, the active one and the one that doesn't sign yet, but only their public parts")
    void jwks_HasEveryPublicKey() throws Exception {
        this.mockMvc.perform(get("/oauth2/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys.length()").value(2))
                .andExpect(jsonPath("$.keys[*].kid", contains("test-1", "test-2")))
                .andExpect(jsonPath("$.keys[*].kty", everyItem(is("RSA"))))
                .andExpect(jsonPath("$.keys[*].d").isEmpty())
                .andExpect(jsonPath("$.keys[*].p").isEmpty());
    }

}
