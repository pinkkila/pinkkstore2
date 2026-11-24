package com.pinkkila.api.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;

/**
 * Writes a Problem Details body (RFC 9457) for security errors. They happen in the filter chain, before Spring MVC,
 * so the MVC exception handlers can't write it.
 * <p>
 * Boot's {@link JsonMapper} has Spring's {@code ProblemDetail} mixin, so the JSON is the same as Spring MVC's.
 */
final class ProblemDetailResponseWriter {

    private final JsonMapper jsonMapper;

    ProblemDetailResponseWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /**
     * Writes the body for the status that's already set on the response. It has no {@code type}, which RFC 9457
     * reads as {@code about:blank}: the status code says everything. Spring Framework 7 leaves an unset type out.
     */
    void write(HttpServletRequest request, HttpServletResponse response, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(response.getStatus()), detail);
        problem.setInstance(URI.create(request.getRequestURI()));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        this.jsonMapper.writeValue(response.getOutputStream(), problem);
    }

}
