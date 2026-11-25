package com.pinkkila.api.shared.web;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Turns exceptions into Problem Details responses (RFC 9457, ADR 0011).
 * <p>
 * {@link ResponseEntityExceptionHandler} already does this for Spring MVC's own exceptions, e.g. 404 for an unknown
 * path or 405 for a wrong method. Those keep {@code about:blank}, because their status says everything. Every 400 for
 * a request the client got wrong becomes {@code invalid-request}, with an {@code errors} list. It's the reason
 * {@code spring.mvc.problemdetails.enabled} isn't set: that only registers Boot's own handler of the same kind,
 * which backs off once this one exists.
 * <p>
 * A module maps its own exceptions in its own handler, e.g. the wallet's {@code WalletProblemHandler}. Mapping them
 * here would make {@code shared} depend on the modules, which already depend on {@code shared}. There's no catch-all
 * {@code @ExceptionHandler(Exception.class)}: it would also catch the 401s that {@code @CurrentUser} and
 * {@code @CurrentCustomer} throw on purpose. Unexpected exceptions go on to {@link ProblemDetailsErrorController}.
 * Errors from the security filter chain (401, 403) never reach Spring MVC: {@code shared.security} writes those.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    static final ProblemType INVALID_REQUEST =
            new ProblemType("invalid-request", "Invalid request", HttpStatus.BAD_REQUEST);

    static final ProblemType CONCURRENT_MODIFICATION =
            new ProblemType("concurrent-modification", "Concurrent modification", HttpStatus.CONFLICT);

    /**
     * Spring MVC sets {@code instance} to the request path and the content type to
     * {@code application/problem+json}. {@code about:blank}: the status says everything.
     */
    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /**
     * Another request changed the same data at the same time, and any retries ran out, e.g. the wallet's. It's
     * Spring's exception, so any module's optimistic locking ends up here.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleConcurrentModification(OptimisticLockingFailureException exception) {
        return CONCURRENT_MODIFICATION.reject(
                "The data was changed by another request at the same time. Try again.");
    }

    /**
     * Every other handler in {@link ResponseEntityExceptionHandler} ends here. A 400 becomes {@code invalid-request}.
     */
    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(Exception exception, @Nullable Object body,
                                                                      HttpHeaders headers, HttpStatusCode statusCode,
                                                                      WebRequest request) {
        if (body == null && exception instanceof ErrorResponse errorResponse) {
            body = errorResponse.updateAndGetBody(getMessageSource(), LocaleContextHolder.getLocale());
        }
        if (statusCode.value() == HttpStatus.BAD_REQUEST.value() && body instanceof ProblemDetail problem) {
            INVALID_REQUEST.applyTo(problem, invalidRequestDetail(exception, problem));
            problem.setProperty("errors", invalidValues(exception));
        }
        return super.handleExceptionInternal(exception, body, headers, statusCode, request);
    }

    /**
     * Spring's default detail, except where it would echo the client's raw input or name Java types.
     */
    private static @Nullable String invalidRequestDetail(Exception exception, ProblemDetail problem) {
        return switch (exception) {
            case MethodArgumentNotValidException _ -> "The request body has invalid values.";
            case HttpMessageNotReadableException _ -> "The request body is missing or isn't valid JSON.";
            case HandlerMethodValidationException _, TypeMismatchException _,
                 MissingServletRequestParameterException _ -> "The request has invalid parameters.";
            default -> problem.getDetail();
        };
    }

    /**
     * The {@code errors} extension member: one {@code { field, message }} per invalid value, or an empty list when
     * no field is to blame, e.g. for unreadable JSON.
     */
    private static List<Map<String, String>> invalidValues(Exception exception) {
        Stream<Map<String, String>> errors = switch (exception) {
            case MethodArgumentNotValidException e -> e.getBindingResult().getFieldErrors().stream()
                    .map(GlobalExceptionHandler::invalidValue);
            case HandlerMethodValidationException e -> e.getParameterValidationResults().stream()
                    .flatMap(result -> result instanceof ParameterErrors errorsOfObject
                            ? errorsOfObject.getFieldErrors().stream().map(GlobalExceptionHandler::invalidValue)
                            : result.getResolvableErrors().stream().map(error -> invalidValue(
                            result.getMethodParameter().getParameterName(), error)));
            case MethodArgumentTypeMismatchException e -> Stream.of(invalidValue(e.getName(), "Invalid value"));
            case TypeMismatchException e -> Stream.of(invalidValue(e.getPropertyName(), "Invalid value"));
            case MissingServletRequestParameterException e ->
                    Stream.of(invalidValue(e.getParameterName(), "is required"));
            default -> Stream.empty();
        };
        return errors.toList();
    }

    private static Map<String, String> invalidValue(FieldError error) {
        // A binding failure, e.g. text for a number, has a technical message, so it gets a generic one
        return invalidValue(error.getField(), error.isBindingFailure() ? "Invalid value" : messageOf(error));
    }

    private static Map<String, String> invalidValue(@Nullable String field, MessageSourceResolvable error) {
        return invalidValue(field, messageOf(error));
    }

    private static Map<String, String> invalidValue(@Nullable String field, String message) {
        return Map.of("field", field != null ? field : "", "message", message);
    }

    private static String messageOf(MessageSourceResolvable error) {
        String message = error.getDefaultMessage();
        return message != null ? message : "Invalid value";
    }

}
