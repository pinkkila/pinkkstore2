package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.TestAccounts;
import com.pinkkila.authserver.account.UserAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Security event logging")
class SecurityEventLoggerTests {

    private static final String WRONG_PASSWORD = "not-the-right-password-123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestAccounts testAccounts;

    @Test
    @DisplayName("Should log a successful login with the user's id and IP address, but not the email")
    void successfulLogin_IsLoggedWithUserId(CapturedOutput output) throws Exception {
        UserAccount account = this.testAccounts.customer();

        login(account.getEmail(), TestAccounts.PASSWORD).andExpect(redirectedUrl("/"));

        assertThat(output).contains("Login succeeded: userId=" + account.getId() + ", ip=127.0.0.1");
        assertThat(output).doesNotContain(account.getEmail()).doesNotContain(TestAccounts.PASSWORD);
    }

    @Test
    @DisplayName("Should log a failed login with the reason, but not the typed email or password")
    void failedLogin_IsLoggedWithoutCredentials(CapturedOutput output) throws Exception {
        UserAccount account = this.testAccounts.customer();

        login(account.getEmail(), WRONG_PASSWORD).andExpect(redirectedUrl("/login?error"));

        assertThat(output).contains("Login failed: reason=BadCredentialsException, ip=127.0.0.1");
        assertThat(output).doesNotContain(account.getEmail()).doesNotContain(WRONG_PASSWORD);
    }

    private ResultActions login(String email, String password) throws Exception {
        return this.mockMvc.perform(post("/login")
                .param("email", email)
                .param("password", password)
                .with(csrf()));
    }

}
