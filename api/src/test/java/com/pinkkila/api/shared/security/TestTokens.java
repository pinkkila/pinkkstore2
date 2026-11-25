package com.pinkkila.api.shared.security;

import org.jspecify.annotations.Nullable;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * Access tokens for MockMvc tests, with the claims auth-server issues (see its {@code AuthorizationCodeFlowTests}).
 * <p>
 * The {@code jwt()} post-processor skips decoding and validation, which {@code JwtValidationTests} covers. By default
 * it maps only the {@code scope} claim to authorities, so these tokens use the api's own converter to get the roles
 * too.
 */
public final class TestTokens {

    public static final List<String> STORE_SCOPES = List.of("openid", "store");

    /** The {@code email} claim of {@link #customer()} tokens. */
    public static final String CUSTOMER_EMAIL = "customer@example.com";

    private TestTokens() {
    }

    /** A customer's token for a new random user. */
    public static JwtRequestPostProcessor customer() {
        return customer(new UserId(UUID.randomUUID()));
    }

    public static JwtRequestPostProcessor customer(UserId userId) {
        return token(userId, STORE_SCOPES, List.of("CUSTOMER"));
    }

    public static JwtRequestPostProcessor token(UserId userId, List<String> scopes, List<String> roles) {
        return token(userId, scopes, roles, CUSTOMER_EMAIL);
    }

    /**
     * @param email the {@code email} claim, or {@code null} for a token without one
     */
    public static JwtRequestPostProcessor token(UserId userId, List<String> scopes, List<String> roles,
                                                @Nullable String email) {
        return jwt()
                .jwt(token -> {
                    token.subject(userId.toString())
                            .claim("scope", scopes)
                            .claim("roles", roles);
                    if (email != null) {
                        token.claim("email", email);
                    }
                })
                .authorities(SecurityConfig.authoritiesConverter());
    }

}
