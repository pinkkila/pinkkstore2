package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.TestAccounts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.security.Principal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@DisplayName("Stored authorizations")
class AuthorizationPersistenceTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestAccounts testAccounts;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RegisteredClientRepository registeredClientRepository;

    @Test
    @DisplayName("Should store the authorization in the database under the user's UUID")
    void flow_StoresAuthorizationUnderUserId() throws Exception {
        AuthorizationCodeFlow.Tokens tokens = new AuthorizationCodeFlow(this.mockMvc)
                .obtainTokens(this.testAccounts.customer());

        Integer rows = this.jdbcTemplate.queryForObject(
                "SELECT count(*) FROM oauth2_authorization WHERE principal_name = ? AND registered_client_id = ?",
                Integer.class, tokens.account().getId().toString(), AuthorizationCodeFlow.CLIENT_ID);

        assertThat(rows).isEqualTo(1);
    }

    @Test
    @DisplayName("Should read a stored authorization back after a restart, including the signed-in user")
    void restart_StoredAuthorizationAndPrincipalCanBeRead() throws Exception {
        AuthorizationCodeFlow flow = new AuthorizationCodeFlow(this.mockMvc);
        AuthorizationCodeFlow.Tokens tokens = flow.obtainTokens(this.testAccounts.customer());

        // A new instance has nothing in memory, like the service after a restart. Reading the principal back fails
        // here if it can't be deserialized from JSON.
        var serviceAfterRestart = new JdbcOAuth2AuthorizationService(this.jdbcTemplate, this.registeredClientRepository);
        OAuth2Authorization authorization =
                serviceAfterRestart.findByToken(tokens.refreshToken(), OAuth2TokenType.REFRESH_TOKEN);

        assertThat(authorization).isNotNull();
        assertThat(authorization.getPrincipalName()).isEqualTo(tokens.account().getId().toString());
        Authentication principal = authorization.getAttribute(Principal.class.getName());
        assertThat(principal).isNotNull();
        assertThat(principal.getName()).isEqualTo(tokens.account().getId().toString());

        this.mockMvc.perform(flow.refreshRequest(tokens.refreshToken()))
                .andExpect(status().isOk());
    }

}
