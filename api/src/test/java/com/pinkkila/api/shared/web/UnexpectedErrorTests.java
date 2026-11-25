package com.pinkkila.api.shared.web;

import com.pinkkila.api.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An unexpected exception through a real server. MockMvc doesn't forward to the error page the way the servlet
 * container does, so this is the only test that shows the whole path: the exception escapes Spring MVC, the
 * container forwards to {@code /error}, and {@link ProblemDetailsErrorController} answers.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, ProblemProbeController.class})
@DisplayName("Unexpected errors through a real server")
class UnexpectedErrorTests {

    @LocalServerPort
    private int port;

    @Test
    @DisplayName("Should answer an unexpected exception with 500 Problem Details, without the exception's message")
    void unexpectedException_Returns500Problem() {
        RestClient client = RestClient.create("http://localhost:" + port);

        client.get().uri("/store/products/problem-probe/unexpected").exchange((request, response) -> {
            String body = response.bodyTo(String.class);
            assertThat(response.getStatusCode().value()).isEqualTo(500);
            assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
            assertThat(body)
                    .contains("\"title\":\"Internal Server Error\"")
                    .contains("\"detail\":\"An unexpected error occurred.\"")
                    .contains("\"instance\":\"/store/products/problem-probe/unexpected\"")
                    .doesNotContain("Secret", "hunter2", "IllegalStateException");
            return null;
        });
    }

}
