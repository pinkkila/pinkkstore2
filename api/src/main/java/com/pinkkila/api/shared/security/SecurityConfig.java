package com.pinkkila.api.shared.security;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.DelegatingJwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collection;

import static org.springframework.security.authorization.AuthorityAuthorizationManager.hasRole;
import static org.springframework.security.oauth2.core.authorization.OAuth2AuthorizationManagers.hasScope;

/**
 * The api is an OAuth2 resource server: every request is authenticated by its bearer token alone, with no session
 * and no cookies.
 * <p>
 * The token's issuer and audience are checked by the decoder that Spring Boot builds from
 * {@code spring.security.oauth2.resourceserver.jwt.*}. Nothing here names an issuer, so a second one can be trusted
 * later with {@code JwtIssuerAuthenticationManagerResolver} (ADR 0001).
 * <p>
 * Public, because controller tests in other modules' packages import it.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
        var authenticationEntryPoint = new ProblemDetailsAuthenticationEntryPoint(jsonMapper);
        var accessDeniedHandler = new ProblemDetailsAccessDeniedHandler(jsonMapper);
        // @formatter:off
        http
                // Checked in order: the first matching rule wins
                .authorizeHttpRequests(authorize -> authorize
                        // Spring Security also checks the internal forward to /error. Without this rule, an exception
                        // on a permitted endpoint would answer 401 or 403 instead of its own status.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // Before the /store/** rule, which would otherwise match first
                        .requestMatchers(HttpMethod.GET, "/store/products/**").permitAll()
                        .requestMatchers("/store/**").access(AuthorizationManagers.allOf(hasScope("store"), hasRole("CUSTOMER")))
                        // Becomes SCOPE_crm plus ROLE_EMPLOYEE in the CRM phase
                        .requestMatchers("/crm/**").denyAll()
                        .requestMatchers("/actuator/health/**").permitAll()
                        .anyRequest().denyAll()
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF attacks ride on cookies the browser sends by itself. A bearer token is never sent that way.
                .csrf(AbstractHttpConfigurer::disable)
                // No CORS: browsers never call the api. The BFF and Next.js server components do.
                // Spring Security 7.1 also serves the OAuth 2.0 Protected Resource Metadata (RFC 9728) at
                // /.well-known/oauth-protected-resource, from a filter that runs before the rules above, and points
                // to it in the WWW-Authenticate header. It can be customized but not turned off.
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        // For requests whose token is invalid
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                // For requests without a token, and for valid tokens that aren't allowed
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                );
        // @formatter:on
        return http.build();
    }

    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter());
        // The principal's name is the sub claim, the user's UUID (ADR 0002). That's the default.
        return converter;
    }

    /**
     * Maps the access token's {@code scope} claim to {@code SCOPE_*} authorities and its {@code roles} claim to
     * {@code ROLE_*} authorities: {@code "scope": ["openid", "store"], "roles": ["CUSTOMER"]} becomes
     * {@code SCOPE_openid, SCOPE_store, ROLE_CUSTOMER}.
     * <p>
     * Tests use it with the {@code jwt()} post-processor, which otherwise maps only the scopes.
     */
    static Converter<Jwt, Collection<GrantedAuthority>> authoritiesConverter() {
        JwtGrantedAuthoritiesConverter scopes = new JwtGrantedAuthoritiesConverter(); // claim "scope", prefix SCOPE_
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        return new DelegatingJwtGrantedAuthoritiesConverter(scopes, roles);
    }

}
