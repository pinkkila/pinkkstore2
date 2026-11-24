package com.pinkkila.api.shared.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The authorization rules and the error responses, with tokens from the {@code jwt()} post-processor. Whether real
 * tokens are validated is tested in {@link JwtValidationTests}.
 */
@WebMvcTest(SecurityProbeController.class)
@Import({SecurityConfig.class, SecurityProbeController.class})
@DisplayName("Security rules")
class SecurityConfigTests {

    @Autowired
    private MockMvc mockMvc;

    @Nested
    @DisplayName("Public products")
    class PublicProducts {

        @Test
        @DisplayName("Should allow anonymous GET requests")
        void anonymousGet_Returns200() throws Exception {
            mockMvc.perform(get("/store/products/probe"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should require a token for other methods than GET")
        void anonymousPost_Returns401() throws Exception {
            mockMvc.perform(post("/store/products/probe"))
                    .andExpect(unauthorizedProblem("/store/products/probe"));
        }

    }

    @Nested
    @DisplayName("Store")
    class Store {

        @Test
        @DisplayName("Should return 401 Problem Details with a WWW-Authenticate header without a token")
        void anonymous_Returns401() throws Exception {
            mockMvc.perform(get("/store/probe"))
                    .andExpect(unauthorizedProblem("/store/probe"))
                    // Spring Security 7.1 also points to the protected resource metadata (RFC 9728)
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                            "Bearer resource_metadata=\"http://localhost/.well-known/oauth-protected-resource\""));
        }

        @Test
        @DisplayName("Should allow a customer token")
        void customer_Returns200() throws Exception {
            mockMvc.perform(get("/store/probe").with(TestTokens.customer()))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should return 403 Problem Details for a token without the CUSTOMER role")
        void withoutCustomerRole_Returns403() throws Exception {
            mockMvc.perform(get("/store/probe").with(TestTokens.token(randomUserId(), TestTokens.STORE_SCOPES,
                            List.of("EMPLOYEE"))))
                    .andExpect(forbiddenProblem("/store/probe"))
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                            containsString("error=\"insufficient_scope\"")));
        }

        @Test
        @DisplayName("Should return 403 for a customer token without the store scope")
        void withoutStoreScope_Returns403() throws Exception {
            mockMvc.perform(get("/store/probe").with(TestTokens.token(randomUserId(), List.of("openid"),
                            List.of("CUSTOMER"))))
                    .andExpect(forbiddenProblem("/store/probe"));
        }

    }

    @Nested
    @DisplayName("Everything else")
    class EverythingElse {

        @Test
        @DisplayName("Should deny the CRM to a customer until the CRM phase")
        void crm_Returns403() throws Exception {
            mockMvc.perform(get("/crm/probe").with(TestTokens.customer()))
                    .andExpect(forbiddenProblem("/crm/probe"));
        }

        @Test
        @DisplayName("Should deny any other path, even to a customer")
        void otherPath_Returns403() throws Exception {
            mockMvc.perform(get("/other/probe").with(TestTokens.customer()))
                    .andExpect(forbiddenProblem("/other/probe"));
        }

        @Test
        @DisplayName("Should publish the protected resource metadata (RFC 9728) without a token")
        void protectedResourceMetadata_Returns200() throws Exception {
            // Served by a filter before the authorization rules, so denyAll doesn't apply
            mockMvc.perform(get("/.well-known/oauth-protected-resource"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resource").value("http://localhost"))
                    .andExpect(jsonPath("$.bearer_methods_supported[0]").value("header"));
        }

        @Test
        @DisplayName("Should let error dispatches through, so an error keeps its own status")
        void errorDispatch_KeepsStatus() throws Exception {
            mockMvc.perform(get("/error")
                            .with(request -> {
                                request.setDispatcherType(DispatcherType.ERROR);
                                return request;
                            })
                            .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 500)
                            .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/store/products/probe"))
                    .andExpect(status().isInternalServerError());
        }

    }

    @Nested
    @DisplayName("@CurrentUser")
    class CurrentUserParameter {

        @Test
        @DisplayName("Should resolve to the token's subject")
        void customer_ResolvesSubject() throws Exception {
            UserId userId = randomUserId();

            mockMvc.perform(get("/store/probe").with(TestTokens.customer(userId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value(userId.toString()));
        }

        @Test
        @DisplayName("Should return 401 instead of null when an endpoint without a token uses it")
        void publicEndpoint_Returns401() throws Exception {
            mockMvc.perform(get("/store/products/probe/current-user"))
                    .andExpect(unauthorizedProblem("/store/products/probe/current-user"));
        }

    }

    private static UserId randomUserId() {
        return new UserId(UUID.randomUUID());
    }

    private static ResultMatcher unauthorizedProblem(String path) {
        return problem(401, "Unauthorized", "A valid bearer token is required.", path);
    }

    private static ResultMatcher forbiddenProblem(String path) {
        return problem(403, "Forbidden", "The access token doesn't allow this request.", path);
    }

    private static ResultMatcher problem(int status, String title, String detail, String path) {
        List<ResultMatcher> matchers = List.of(
                status().is(status),
                content().contentType(MediaType.APPLICATION_PROBLEM_JSON),
                // No type means "about:blank" (RFC 9457). Spring Framework 7 leaves it out.
                jsonPath("$.type").doesNotExist(),
                jsonPath("$.title").value(title),
                jsonPath("$.status").value(status),
                jsonPath("$.detail").value(detail),
                jsonPath("$.instance").value(path));
        return result -> {
            for (ResultMatcher matcher : matchers) {
                matcher.match(result);
            }
        };
    }

}
