package com.pinkkila.api.shared.web;

import com.pinkkila.api.shared.security.SecurityConfig;
import com.pinkkila.api.shared.security.TestTokens;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import java.util.List;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The shared problem types and the {@code about:blank} cases, through the test-only {@link ProblemProbeController}.
 * The type URIs are written out in full: they're the contract with clients (ADR 0011).
 */
@WebMvcTest(ProblemProbeController.class)
@Import({SecurityConfig.class, ProblemProbeController.class, ProblemDetailsErrorController.class})
@DisplayName("Problem Details")
class ProblemDetailsTests {

    private static final String TYPES = "https://github.com/pinkkila/pinkkstore2/blob/main/docs/problem-types.md#";

    @Autowired
    private MockMvc mockMvc;

    @Nested
    @DisplayName("invalid-request")
    class InvalidRequest {

        @Test
        @DisplayName("Should list every invalid field of a request body")
        void invalidBody_ListsFields() throws Exception {
            mockMvc.perform(post("/store/problem-probe/body").with(TestTokens.customer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "name": " ", "quantity": 0 }
                                    """))
                    .andExpect(invalidRequest("/store/problem-probe/body", "The request body has invalid values."))
                    .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("name", "quantity")))
                    .andExpect(jsonPath("$.errors[*].message")
                            .value(containsInAnyOrder("must not be blank", "must be greater than 0")));
        }

        @Test
        @DisplayName("Should return an empty errors list for a body that isn't valid JSON")
        void unreadableBody_HasNoFields() throws Exception {
            mockMvc.perform(post("/store/problem-probe/body").with(TestTokens.customer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ not json"))
                    .andExpect(invalidRequest("/store/problem-probe/body",
                            "The request body is missing or isn't valid JSON."))
                    .andExpect(jsonPath("$.errors").isEmpty());
        }

        @Test
        @DisplayName("Should name a parameter that breaks its constraint")
        void parameterConstraint_NamesParameter() throws Exception {
            mockMvc.perform(get("/store/products/problem-probe/params").param("quantity", "0"))
                    .andExpect(invalidRequest("/store/products/problem-probe/params",
                            "The request has invalid parameters."))
                    .andExpect(jsonPath("$.errors.length()").value(1))
                    .andExpect(jsonPath("$.errors[0].field").value("quantity"))
                    .andExpect(jsonPath("$.errors[0].message").value("must be greater than 0"));
        }

        @Test
        @DisplayName("Should name a parameter of the wrong type, without echoing its value")
        void parameterOfWrongType_NamesParameter() throws Exception {
            mockMvc.perform(get("/store/products/problem-probe/params").param("quantity", "lots"))
                    .andExpect(invalidRequest("/store/products/problem-probe/params",
                            "The request has invalid parameters."))
                    .andExpect(jsonPath("$.errors[0].field").value("quantity"))
                    .andExpect(jsonPath("$.errors[0].message").value("Invalid value"))
                    .andExpect(content().string(not(containsString("lots"))));
        }

        @Test
        @DisplayName("Should name a missing parameter")
        void missingParameter_NamesParameter() throws Exception {
            mockMvc.perform(get("/store/products/problem-probe/params"))
                    .andExpect(invalidRequest("/store/products/problem-probe/params",
                            "The request has invalid parameters."))
                    .andExpect(jsonPath("$.errors[0].field").value("quantity"))
                    .andExpect(jsonPath("$.errors[0].message").value("is required"));
        }

        private static ResultMatcher invalidRequest(String path, String detail) {
            return problem(400, TYPES + "invalid-request", "Invalid request", detail, path);
        }

    }

    @Nested
    @DisplayName("concurrent-modification")
    class ConcurrentModification {

        @Test
        @DisplayName("Should return 409 when another request changed the data at the same time")
        void optimisticLockingFailure_Returns409() throws Exception {
            mockMvc.perform(get("/store/products/problem-probe/conflict"))
                    .andExpect(problem(409, TYPES + "concurrent-modification", "Concurrent modification",
                            "The data was changed by another request at the same time. Try again.",
                            "/store/products/problem-probe/conflict"));
        }

    }

    @Nested
    @DisplayName("about:blank")
    class AboutBlank {

        @Test
        @DisplayName("Should keep about:blank when the status says everything, e.g. 405")
        void methodNotAllowed_HasNoType() throws Exception {
            mockMvc.perform(put("/store/problem-probe/body").with(TestTokens.customer()))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").doesNotExist())
                    .andExpect(jsonPath("$.title").value("Method Not Allowed"))
                    .andExpect(jsonPath("$.errors").doesNotExist());
        }

        @Test
        @DisplayName("Should answer Boot's error page with 500 Problem Details, without the exception's message")
        void errorPage_Returns500Problem() throws Exception {
            // The forward that the servlet container makes after an unexpected exception
            mockMvc.perform(get("/error")
                            .with(request -> {
                                request.setDispatcherType(DispatcherType.ERROR);
                                return request;
                            })
                            .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 500)
                            .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/store/products")
                            .requestAttr(RequestDispatcher.ERROR_EXCEPTION, new IllegalStateException("Secret")))
                    .andExpect(status().isInternalServerError())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").doesNotExist())
                    .andExpect(jsonPath("$.title").value("Internal Server Error"))
                    .andExpect(jsonPath("$.status").value(500))
                    .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                    .andExpect(jsonPath("$.instance").value("/store/products"))
                    .andExpect(content().string(not(containsString("Secret"))));
        }

    }

    private static ResultMatcher problem(int status, String type, String title, String detail, String path) {
        List<ResultMatcher> matchers = List.of(
                status().is(status),
                content().contentType(MediaType.APPLICATION_PROBLEM_JSON),
                jsonPath("$.type").value(type),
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
