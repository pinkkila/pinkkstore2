package com.pinkkila.api.shared.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * Answers a request without a valid token: no token, or one that is expired, wrongly signed, from another issuer or
 * for another audience.
 * <p>
 * Spring's {@link BearerTokenAuthenticationEntryPoint} sets the status and the {@code WWW-Authenticate} header that
 * RFC 6750 requires, e.g. {@code Bearer error="invalid_token", error_description="Jwt expired at ..."}. This class
 * adds the Problem Details body. The status is usually 401, but 400 for a malformed request, e.g. with two tokens.
 */
final class ProblemDetailsAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final AuthenticationEntryPoint bearerTokenEntryPoint = new BearerTokenAuthenticationEntryPoint();

    private final ProblemDetailResponseWriter writer;

    ProblemDetailsAuthenticationEntryPoint(JsonMapper jsonMapper) {
        this.writer = new ProblemDetailResponseWriter(jsonMapper);
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException exception) throws IOException, ServletException {
        this.bearerTokenEntryPoint.commence(request, response, exception);
        // The reason is in the WWW-Authenticate header. The body stays general.
        this.writer.write(request, response, "A valid bearer token is required.");
    }

}
