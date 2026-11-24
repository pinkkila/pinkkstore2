package com.pinkkila.api.shared.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * Answers a request whose token is valid but not allowed here, e.g. a token without the {@code store} scope or the
 * {@code CUSTOMER} role.
 * <p>
 * Spring's {@link BearerTokenAccessDeniedHandler} sets 403 and {@code WWW-Authenticate: Bearer
 * error="insufficient_scope"}, Spring's default for resource servers. This class adds the Problem Details body.
 */
final class ProblemDetailsAccessDeniedHandler implements AccessDeniedHandler {

    private final AccessDeniedHandler bearerTokenAccessDeniedHandler = new BearerTokenAccessDeniedHandler();

    private final ProblemDetailResponseWriter writer;

    ProblemDetailsAccessDeniedHandler(JsonMapper jsonMapper) {
        this.writer = new ProblemDetailResponseWriter(jsonMapper);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException, ServletException {
        this.bearerTokenAccessDeniedHandler.handle(request, response, exception);
        this.writer.write(request, response, "The access token doesn't allow this request.");
    }

}
