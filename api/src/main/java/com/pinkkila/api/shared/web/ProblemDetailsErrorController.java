package com.pinkkila.api.shared.web;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Answers Spring Boot's error page ({@code /error}) with Problem Details, instead of Boot's
 * {@code { timestamp, status, error, path }} JSON. As an {@link ErrorController}, it replaces Boot's
 * {@code BasicErrorController}.
 * <p>
 * The servlet container forwards here when an exception escapes Spring MVC unhandled: an unexpected exception,
 * which the container logs with its stack trace, or an error thrown outside Spring MVC. The response never contains
 * the exception's message, which could reveal internals.
 */
@RestController
class ProblemDetailsErrorController implements ErrorController {

    static final String UNEXPECTED_ERROR_DETAIL = "An unexpected error occurred.";

    @RequestMapping("${server.error.path:/error}")
    ResponseEntity<ProblemDetail> error(HttpServletRequest request) {
        HttpStatus status = status(request);
        // about:blank: the status says everything, and the title is its reason phrase
        ProblemDetail problem = ProblemDetail.forStatus(status);
        if (status.is5xxServerError()) {
            problem.setDetail(UNEXPECTED_ERROR_DETAIL);
        }
        if (request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String path) {
            // The request that failed, not /error
            problem.setInstance(URI.create(path));
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    private static HttpStatus status(HttpServletRequest request) {
        if (request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer code) {
            HttpStatus status = HttpStatus.resolve(code);
            if (status != null) {
                return status;
            }
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

}
