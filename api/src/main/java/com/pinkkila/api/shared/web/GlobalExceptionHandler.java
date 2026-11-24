package com.pinkkila.api.shared.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns exceptions into Problem Details responses (RFC 9457).
 * <p>
 * {@link ResponseEntityExceptionHandler} already does this for Spring MVC's own exceptions, e.g. 400 for a
 * malformed path variable or 404 for an unknown path. Spring Boot's equivalent, from
 * {@code spring.mvc.problemdetails.enabled}, backs off once this handler exists.
 * <p>
 * The domain exceptions are mapped here, so they don't need to know about HTTP. Errors from the security filter
 * chain (401, 403) never reach Spring MVC: {@code shared.security} writes those.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /**
     * Spring MVC sets {@code instance} to the request path and the content type to
     * {@code application/problem+json}. No {@code type} for now, which RFC 9457 reads as {@code about:blank}.
     */
    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

}
