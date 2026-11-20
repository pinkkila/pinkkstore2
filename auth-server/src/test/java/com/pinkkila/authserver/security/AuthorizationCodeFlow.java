package com.pinkkila.authserver.security;

import com.jayway.jsonpath.JsonPath;
import com.pinkkila.authserver.TestAccounts;
import com.pinkkila.authserver.account.UserAccount;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the authorization code flow the way the BFF and the browser do: form login, an authorization request with PKCE,
 * and the code exchange with the client secret. There's no consent step, because consent is turned off for our own
 * clients. The client values match {@code application.yaml}.
 */
final class AuthorizationCodeFlow {

    static final String CLIENT_ID = "store-bff";
    static final String CLIENT_SECRET = "store-bff-dev-secret";
    static final String REDIRECT_URI = "http://localhost:8080/login/oauth2/code/store-bff";
    static final String SCOPE = "openid store";
    static final String STATE = "test-state";
    static final String NONCE = "test-nonce";

    private final MockMvc mockMvc;

    AuthorizationCodeFlow(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    /**
     * Signs in with the login form and returns the login session.
     */
    MockHttpSession login(UserAccount account) throws Exception {
        MockHttpSession session = new MockHttpSession();
        this.mockMvc.perform(post("/login")
                        .session(session)
                        .param("email", account.getEmail())
                        .param("password", TestAccounts.PASSWORD)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(authenticated());
        return session;
    }

    MockHttpServletRequestBuilder authorizationRequest(Pkce pkce, String redirectUri) {
        return authorizationRequest(pkce, redirectUri, SCOPE);
    }

    MockHttpServletRequestBuilder authorizationRequest(Pkce pkce, String redirectUri, String scope) {
        MockHttpServletRequestBuilder request = get("/oauth2/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", CLIENT_ID)
                .queryParam("scope", scope)
                .queryParam("state", STATE)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("nonce", NONCE);
        if (pkce != null) {
            request.queryParam("code_challenge", pkce.challenge())
                    .queryParam("code_challenge_method", "S256");
        }
        return request;
    }

    /**
     * Sends the authorization request in the login session and returns the redirect back to the client.
     */
    String authorize(MockHttpSession session, Pkce pkce) throws Exception {
        MvcResult result = this.mockMvc.perform(authorizationRequest(pkce, REDIRECT_URI).session(session)).andReturn();
        assertThat(result.getResponse().getStatus())
                .as("redirect back to the client, with no consent page")
                .isEqualTo(HttpStatus.FOUND.value());
        return result.getResponse().getRedirectedUrl();
    }

    String authorizationCode(MockHttpSession session, Pkce pkce) throws Exception {
        String code = queryParam(authorize(session, pkce), "code");
        assertThat(code).isNotBlank();
        return code;
    }

    MockHttpServletRequestBuilder tokenRequest(String code, String codeVerifier, String clientSecret) {
        return post("/oauth2/token")
                .with(httpBasic(CLIENT_ID, clientSecret))
                .param("grant_type", "authorization_code")
                .param("code", code)
                .param("redirect_uri", REDIRECT_URI)
                .param("code_verifier", codeVerifier);
    }

    MockHttpServletRequestBuilder refreshRequest(String refreshToken) {
        return post("/oauth2/token")
                .with(httpBasic(CLIENT_ID, CLIENT_SECRET))
                .param("grant_type", "refresh_token")
                .param("refresh_token", refreshToken);
    }

    /**
     * Runs the whole flow for the account and returns the tokens together with the login session they belong to.
     */
    Tokens obtainTokens(UserAccount account) throws Exception {
        MockHttpSession session = login(account);
        Pkce pkce = Pkce.generate();
        String code = authorizationCode(session, pkce);
        String body = this.mockMvc.perform(tokenRequest(code, pkce.verifier(), CLIENT_SECRET))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return new Tokens(account, session, JsonPath.read(body, "$.access_token"),
                JsonPath.read(body, "$.refresh_token"), JsonPath.read(body, "$.id_token"));
    }

    static String queryParam(String url, String name) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
    }

    record Tokens(UserAccount account, MockHttpSession session, String accessToken, String refreshToken,
                  String idToken) {
    }

    /**
     * A PKCE code verifier and its S256 code challenge (RFC 7636).
     */
    record Pkce(String verifier, String challenge) {

        private static final SecureRandom RANDOM = new SecureRandom();

        static Pkce generate() throws NoSuchAlgorithmException {
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return new Pkce(verifier, Base64.getUrlEncoder().withoutPadding().encodeToString(hash));
        }

    }

}
