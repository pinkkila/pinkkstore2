package com.pinkkila.api.shared.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.Objects;

/**
 * A Problem Details type of the api's own (RFC 9457): a slug, a fixed title and a status. Errors whose status says
 * everything, such as 401, 404 or 500, have no type of their own, which RFC 9457 reads as {@code about:blank}.
 * <p>
 * The type URI is a link to the type's section in {@code docs/problem-types.md}, so opening it shows the
 * documentation. Clients identify an error by this URI, so it's the same in every environment and never changes.
 * Each module declares the types it owns next to its exception handler (ADR 0011).
 *
 * @param slug  the URI's last part, and the heading of the type's section in {@code docs/problem-types.md}
 * @param title the same for every occurrence (RFC 9457, section 3.1.3)
 */
public record ProblemType(String slug, String title, HttpStatus status) {

    /**
     * Every type URI starts with this. Change it only together with the docs, and treat a change as a breaking change
     * for clients.
     */
    public static final String BASE_URI = "https://github.com/pinkkila/pinkkstore2/blob/main/docs/problem-types.md#";

    private static final Logger log = LoggerFactory.getLogger(ProblemType.class);

    public ProblemType {
        Objects.requireNonNull(slug);
        Objects.requireNonNull(title);
        Objects.requireNonNull(status);
    }

    public URI uri() {
        return URI.create(BASE_URI + slug);
    }

    /**
     * A response body for a request rejected with this problem. It's logged at WARN with the type and the status
     * only, never the request's body or personal data.
     *
     * @param detail this occurrence's explanation for the client
     */
    public ProblemDetail reject(String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        applyTo(problem, detail);
        return problem;
    }

    /**
     * Turns a {@link ProblemDetail} that Spring MVC created into this type, and logs it like {@link #reject}.
     */
    void applyTo(ProblemDetail problem, String detail) {
        problem.setType(uri());
        problem.setTitle(title);
        problem.setDetail(detail);
        log.warn("Request rejected: type={}, status={}", slug, status.value());
    }

}
