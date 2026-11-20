package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.pinkkila.authserver.security.AuthorizationCodeFlow.REDIRECT_URI;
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
    @DisplayName("Should publish only the public part of the configured signing key")
    void jwks_HasConfiguredPublicKey() throws Exception {
        this.mockMvc.perform(get("/oauth2/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys.length()").value(1))
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].kid").value("test-1"))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

}
