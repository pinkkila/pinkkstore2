package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.TestAccounts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The job runs on its schedule during tests too. The tests only check which rows exist afterwards, so the outcome is
 * the same if the scheduled run happens to delete a row first.
 */
@IntegrationTest
@DisplayName("Cleanup of expired authorizations")
class AuthorizationCleanupJobTests {

    private static final Instant NOW = Instant.now();

    @Autowired
    private AuthorizationCleanupJob cleanupJob;

    @Autowired
    private OAuth2AuthorizationService authorizationService;

    @Autowired
    private RegisteredClientRepository registeredClientRepository;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestAccounts testAccounts;

    @Test
    @DisplayName("Should delete an authorization whose tokens all expired more than a day ago")
    void allTokensExpiredLongAgo_IsDeleted() {
        Instant loggedIn = NOW.minus(Duration.ofDays(3));
        OAuth2Authorization authorization = save(authorization()
                .accessToken(accessToken(loggedIn, loggedIn.plus(Duration.ofMinutes(5))))
                .refreshToken(refreshToken(loggedIn, loggedIn.plus(Duration.ofHours(24)))));

        this.cleanupJob.deleteExpiredAuthorizations();

        assertThat(this.authorizationService.findById(authorization.getId())).isNull();
    }

    @Test
    @DisplayName("Should keep an authorization whose refresh token expired less than a day ago, so logout still accepts its ID token")
    void lastTokenExpiredRecently_IsKept() {
        Instant loggedIn = NOW.minus(Duration.ofHours(25));
        OAuth2Authorization authorization = save(authorization()
                .accessToken(accessToken(loggedIn, loggedIn.plus(Duration.ofMinutes(5))))
                .refreshToken(refreshToken(loggedIn, loggedIn.plus(Duration.ofHours(24)))));

        this.cleanupJob.deleteExpiredAuthorizations();

        assertThat(this.authorizationService.findById(authorization.getId())).isNotNull();
    }

    @Test
    @DisplayName("Should keep an authorization while one of its tokens is still valid, however long ago the others expired")
    void oneTokenStillValid_IsKept() {
        Instant loggedIn = NOW.minus(Duration.ofDays(3));
        OAuth2Authorization authorization = save(authorization()
                .accessToken(accessToken(loggedIn, loggedIn.plus(Duration.ofMinutes(5))))
                .refreshToken(refreshToken(loggedIn, NOW.plus(Duration.ofHours(1)))));

        this.cleanupJob.deleteExpiredAuthorizations();

        assertThat(this.authorizationService.findById(authorization.getId())).isNotNull();
    }

    @Test
    @DisplayName("Should delete an authorization whose code was never exchanged, once the code expired more than a day ago")
    void unusedCodeExpiredLongAgo_IsDeleted() {
        Instant issued = NOW.minus(Duration.ofDays(2));
        OAuth2Authorization authorization = save(authorization()
                .token(new OAuth2AuthorizationCode(randomValue(), issued, issued.plus(Duration.ofMinutes(5)))));

        this.cleanupJob.deleteExpiredAuthorizations();

        assertThat(this.authorizationService.findById(authorization.getId())).isNull();
    }

    @Test
    @DisplayName("Should keep the authorization of a user who just signed in, so the refresh token keeps working")
    void freshLogin_IsKeptAndCanRefresh() throws Exception {
        AuthorizationCodeFlow flow = new AuthorizationCodeFlow(this.mockMvc);
        AuthorizationCodeFlow.Tokens tokens = flow.obtainTokens(this.testAccounts.customer());

        this.cleanupJob.deleteExpiredAuthorizations();

        assertThat(this.authorizationService.findByToken(tokens.refreshToken(), OAuth2TokenType.REFRESH_TOKEN))
                .isNotNull();
        this.mockMvc.perform(flow.refreshRequest(tokens.refreshToken()))
                .andExpect(status().isOk());
    }

    private OAuth2Authorization.Builder authorization() {
        return OAuth2Authorization
                .withRegisteredClient(this.registeredClientRepository.findByClientId(AuthorizationCodeFlow.CLIENT_ID))
                .principalName(UUID.randomUUID().toString())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE);
    }

    private OAuth2Authorization save(OAuth2Authorization.Builder builder) {
        OAuth2Authorization authorization = builder.build();
        this.authorizationService.save(authorization);
        assertThat(this.authorizationService.findById(authorization.getId())).as("saved").isNotNull();
        return authorization;
    }

    private static OAuth2AccessToken accessToken(Instant issuedAt, Instant expiresAt) {
        return new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, randomValue(), issuedAt, expiresAt);
    }

    private static OAuth2RefreshToken refreshToken(Instant issuedAt, Instant expiresAt) {
        return new OAuth2RefreshToken(randomValue(), issuedAt, expiresAt);
    }

    private static String randomValue() {
        return UUID.randomUUID().toString();
    }

}
