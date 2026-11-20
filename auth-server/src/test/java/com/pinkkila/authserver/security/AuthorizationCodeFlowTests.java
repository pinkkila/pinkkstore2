package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.TestAccounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import static com.pinkkila.authserver.security.AuthorizationCodeFlow.CLIENT_ID;
import static com.pinkkila.authserver.security.AuthorizationCodeFlow.NONCE;
import static com.pinkkila.authserver.security.AuthorizationCodeFlow.STATE;
import static com.pinkkila.authserver.security.AuthorizationCodeFlow.queryParam;
import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@DisplayName("Authorization code flow")
class AuthorizationCodeFlowTests {

    private static final String ISSUER = "http://localhost:9000";

    private static final String API_AUDIENCE = "pinkkstore-api";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private TestAccounts testAccounts;

    private AuthorizationCodeFlow flow;

    @BeforeEach
    void setUp() {
        this.flow = new AuthorizationCodeFlow(this.mockMvc);
    }

    @Test
    @DisplayName("Should redirect back to the client with a code and the original state, without a consent page")
    void authorize_SignedIn_RedirectsWithCodeAndState() throws Exception {
        var session = this.flow.login(this.testAccounts.customer());

        String redirect = this.flow.authorize(session, AuthorizationCodeFlow.Pkce.generate());

        assertThat(redirect).startsWith(AuthorizationCodeFlow.REDIRECT_URI);
        assertThat(queryParam(redirect, "code")).isNotBlank();
        assertThat(queryParam(redirect, "state")).isEqualTo(STATE);
    }

    @Test
    @DisplayName("Should issue an access token, a refresh token and an ID token with the user's UUID as the subject")
    void tokens_HaveUserIdAsSubject() throws Exception {
        var tokens = this.flow.obtainTokens(this.testAccounts.customer());
        String userId = tokens.account().getId().toString();

        Jwt accessToken = this.jwtDecoder.decode(tokens.accessToken());
        Jwt idToken = this.jwtDecoder.decode(tokens.idToken());

        assertThat(tokens.refreshToken()).isNotBlank();
        assertThat(accessToken.getHeaders()).containsEntry("kid", "test-1");
        assertThat(accessToken.getIssuer()).hasToString(ISSUER);
        assertThat(accessToken.getSubject()).isEqualTo(userId);
        assertThat(idToken.getSubject()).isEqualTo(userId);
    }

    @Test
    @DisplayName("Should issue the access token for the api, with the granted scopes, the roles and the email")
    void accessToken_HasAudienceScopesRolesAndEmail() throws Exception {
        var tokens = this.flow.obtainTokens(this.testAccounts.customer());

        Jwt accessToken = this.jwtDecoder.decode(tokens.accessToken());

        assertThat(accessToken.getAudience()).containsExactly(API_AUDIENCE);
        assertThat(accessToken.getClaimAsStringList("scope")).containsExactlyInAnyOrder("openid", "store");
        assertThat(accessToken.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(accessToken.getClaimAsString("email")).isEqualTo(tokens.account().getEmail());
    }

    @Test
    @DisplayName("Should put the account's own roles into the access token")
    void accessToken_ForEmployee_HasEmployeeRole() throws Exception {
        var tokens = this.flow.obtainTokens(this.testAccounts.employee());

        Jwt accessToken = this.jwtDecoder.decode(tokens.accessToken());

        assertThat(accessToken.getClaimAsStringList("roles")).containsExactly("EMPLOYEE");
    }

    @Test
    @DisplayName("Should issue the ID token for the BFF only, with identifiers and timestamps but no email or roles")
    void idToken_IsForTheBffWithoutPersonalData() throws Exception {
        var tokens = this.flow.obtainTokens(this.testAccounts.customer());

        Jwt idToken = this.jwtDecoder.decode(tokens.idToken());

        assertThat(idToken.getIssuer()).hasToString(ISSUER);
        assertThat(idToken.getAudience()).containsExactly(CLIENT_ID);
        assertThat(idToken.getClaimAsString("nonce")).isEqualTo(NONCE);
        assertThat(idToken.getClaims().keySet())
                .as("the BFF sends the ID token through the browser on logout, so it carries no personal data (ADR 0004)")
                .isSubsetOf("iss", "sub", "aud", "azp", "auth_time", "exp", "iat", "jti", "nonce", "sid");
    }

}
