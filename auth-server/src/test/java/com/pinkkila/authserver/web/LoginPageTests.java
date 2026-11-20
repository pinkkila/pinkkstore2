package com.pinkkila.authserver.web;

import com.pinkkila.authserver.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@DisplayName("Login page")
class LoginPageTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Should show the login form with a CSRF token and a link to sign-up")
    void login_ShowsFormWithCsrfToken() throws Exception {
        this.mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"email\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("href=\"/register\"")))
                .andExpect(content().string(not(containsString("Wrong email or password"))));
    }

    @Test
    @DisplayName("Should say that the email or password was wrong without saying which")
    void login_WithError_ShowsGenericMessage() throws Exception {
        this.mockMvc.perform(get("/login").queryParam("error", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Wrong email or password.")));
    }

    @Test
    @DisplayName("Should confirm a new account after sign-up")
    void login_AfterRegistration_ShowsConfirmation() throws Exception {
        this.mockMvc.perform(get("/login").queryParam("registered", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your account has been created.")));
    }

    @Test
    @DisplayName("Should serve the stylesheet without signing in")
    void stylesheet_IsPublic() throws Exception {
        this.mockMvc.perform(get("/css/auth.css"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Should show a friendly error page for an unknown page")
    void unknownPage_ShowsErrorPage() throws Exception {
        this.mockMvc.perform(get("/error").requestAttr("jakarta.servlet.error.status_code", 404)
                        .accept("text/html"))
                .andExpect(content().string(containsString("Page not found")));
    }

}
