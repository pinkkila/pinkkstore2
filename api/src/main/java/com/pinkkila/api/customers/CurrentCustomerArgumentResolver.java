package com.pinkkila.api.customers;

import com.pinkkila.api.shared.security.UserId;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Fills {@link CurrentCustomer @CurrentCustomer} parameters: the token's {@code sub} and {@code email} go to
 * {@link CustomerService#getOrCreate(UserId, String)}.
 * <p>
 * Authentication errors thrown here become 401 Problem Details: Spring Security's {@code ExceptionTranslationFilter}
 * catches them on the way out.
 */
final class CurrentCustomerArgumentResolver implements HandlerMethodArgumentResolver {

    // Looked up on use: every @WebMvcTest includes this resolver, and most of them have no CustomerService
    private final ObjectProvider<CustomerService> customerService;

    CurrentCustomerArgumentResolver(ObjectProvider<CustomerService> customerService) {
        this.customerService = customerService;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentCustomer.class)
                && parameter.getParameterType().equals(CustomerId.class);
    }

    @Override
    public CustomerId resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
                                      NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            // Only reachable if @CurrentCustomer is on an endpoint that doesn't require a token
            throw new AuthenticationCredentialsNotFoundException("@CurrentCustomer needs an authenticated bearer token");
        }
        Jwt jwt = token.getToken();
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            // auth-server always sets it (ADR 0002), so a token without it isn't one of ours to provision from
            throw new InvalidBearerTokenException("The access token has no email claim");
        }
        return customerService.getObject().getOrCreate(UserId.fromString(jwt.getSubject()), email);
    }

}
