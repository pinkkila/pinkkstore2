package com.pinkkila.authserver.web;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.TestAccounts;
import com.pinkkila.authserver.account.UserAccount;
import com.pinkkila.authserver.account.UserAccountRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@IntegrationTest
@DisplayName("Sign-up")
class RegistrationTests {

    private static final String PASSWORD = "correct horse battery staple";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository accounts;

    @Autowired
    private TestAccounts testAccounts;

    @Test
    @DisplayName("Should show the sign-up form without signing in")
    void form_IsPublic() throws Exception {
        this.mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"));
    }

    @Test
    @DisplayName("Should create a customer with a bcrypt hash and a lower-cased email, then go to the login page")
    void register_ValidForm_CreatesCustomer() throws Exception {
        String email = TestAccounts.uniqueEmail();

        this.mockMvc.perform(registration(email.toUpperCase(), PASSWORD, PASSWORD))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login?registered"));

        UserAccount account = this.accounts.findByEmail(email).orElseThrow();
        assertThat(account.getPasswordHash()).startsWith("{bcrypt}");
        assertThat(account.roleNames()).containsExactly("CUSTOMER");
        assertThat(account.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("Should ignore a posted role, so sign-up can only create customers")
    void register_WithRoleParameter_IgnoresIt() throws Exception {
        String email = TestAccounts.uniqueEmail();

        this.mockMvc.perform(registration(email, PASSWORD, PASSWORD).param("role", "ADMIN").param("roles", "ADMIN"))
                .andExpect(status().isFound());

        assertThat(this.accounts.findByEmail(email).orElseThrow().roleNames()).containsExactly("CUSTOMER");
    }

    @Test
    @DisplayName("Should show field errors for an invalid email, a short password and a mismatched confirmation")
    void register_InvalidForm_ShowsErrorsAndCreatesNothing() throws Exception {
        this.mockMvc.perform(registration("not-an-email", "short", "short"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrorCode("registrationForm", "email", "Email"))
                .andExpect(model().attributeHasFieldErrorCode("registrationForm", "password", "Size"));

        String email = TestAccounts.uniqueEmail();
        this.mockMvc.perform(registration(email, PASSWORD, PASSWORD + " typo"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrorCode("registrationForm", "passwordConfirmation", "mismatch"));

        assertThat(this.accounts.existsByEmail(email)).isFalse();
    }

    @Test
    @DisplayName("Should reject an email that is already registered, even in different letter case")
    void register_DuplicateEmail_ShowsError() throws Exception {
        UserAccount existing = this.testAccounts.customer();

        this.mockMvc.perform(registration(existing.getEmail().toUpperCase(), PASSWORD, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrorCode("registrationForm", "email", "taken"));
    }

    @Test
    @DisplayName("Should reject a sign-up without a CSRF token")
    void register_WithoutCsrfToken_IsForbidden() throws Exception {
        this.mockMvc.perform(post("/register")
                        .param("email", TestAccounts.uniqueEmail())
                        .param("password", PASSWORD)
                        .param("passwordConfirmation", PASSWORD))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should take a new user from the store's sign-in request through sign-up and login back to the store")
    void journey_FromAuthorizationRequestThroughSignUpBackToClient() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = TestAccounts.uniqueEmail();

        // 1. The BFF sends the browser to the authorization endpoint. Not signed in, so it goes to the login page.
        this.mockMvc.perform(authorizationRequest().session(session).accept(MediaType.TEXT_HTML))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));

        // 2. The user follows "Create an account" and signs up
        this.mockMvc.perform(get("/register").session(session)).andExpect(status().isOk());
        this.mockMvc.perform(registration(email, PASSWORD, PASSWORD).session(session))
                .andExpect(redirectedUrl("/login?registered"));

        // 3. Signing in continues the saved authorization request
        String savedRequest = this.mockMvc.perform(post("/login")
                        .session(session)
                        .param("email", email)
                        .param("password", PASSWORD)
                        .with(csrf()))
                .andExpect(status().isFound())
                .andReturn().getResponse().getRedirectedUrl();
        assertThat(savedRequest).contains("/oauth2/authorize");

        // 4. The authorization endpoint redirects back to the BFF with a code. A URI, because get(String) would
        //    encode the already-encoded query again.
        String redirect = this.mockMvc.perform(get(URI.create(savedRequest)).session(session))
                .andExpect(status().isFound())
                .andReturn().getResponse().getRedirectedUrl();
        assertThat(redirect).startsWith("http://localhost:8080/login/oauth2/code/store-bff").contains("code=");
    }

    private static MockHttpServletRequestBuilder registration(String email, String password, String confirmation) {
        return post("/register")
                .param("email", email)
                .param("password", password)
                .param("passwordConfirmation", confirmation)
                .with(csrf());
    }

    private static MockHttpServletRequestBuilder authorizationRequest() throws Exception {
        String verifier = "journey-test-code-verifier-0123456789-abcdefghijklmnop";
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        return get("/oauth2/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", "store-bff")
                .queryParam("scope", "openid email store")
                .queryParam("state", "journey-state")
                .queryParam("redirect_uri", "http://localhost:8080/login/oauth2/code/store-bff")
                .queryParam("code_challenge", challenge)
                .queryParam("code_challenge_method", "S256");
    }

}
