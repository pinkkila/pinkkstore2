package com.pinkkila.authserver.security;

import com.pinkkila.authserver.account.UserAccount;
import com.pinkkila.authserver.account.UserAccountRepository;
import com.pinkkila.authserver.account.UserId;
import com.pinkkila.authserver.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

import java.util.ArrayList;
import java.util.Collections;

/**
 * Adds the claims the api and the BFF need. {@code sub} isn't set here: it's already the user's UUID, because the
 * principal's name is the UUID (see {@link AccountUserDetailsService}).
 * <p>
 * The account is loaded from the database every time a token is issued, including on refresh, so roles and the
 * enabled status are always current. A disabled account can't refresh its tokens.
 */
@Configuration(proxyBeanMethods = false)
class TokenCustomizerConfig {

    private static final OAuth2TokenType ID_TOKEN = new OAuth2TokenType(OidcParameterNames.ID_TOKEN);

    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> tokenCustomizer(UserAccountRepository accounts, AppProperties app) {
        return context -> {
            if (!(context.getPrincipal().getPrincipal() instanceof UserDetails)) {
                return; // not a token for a signed-in user
            }
            UserId userId = UserId.fromString(context.getPrincipal().getName());
            UserAccount account = accounts.findById(userId)
                    .filter(UserAccount::isEnabled)
                    .orElseThrow(() -> new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT));

            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                // The claims are also stored as JSON with the authorization. Spring Security only reads back
                // allowlisted collection types, which include ArrayList and Collections.singletonList but not the
                // JDK's List.of() or Stream.toList() types.
                context.getClaims().audience(Collections.singletonList(app.apiAudience()));
                context.getClaims().claim("roles", new ArrayList<>(account.roleNames()));
                context.getClaims().claim("email", account.getEmail());
            }
            if (ID_TOKEN.equals(context.getTokenType()) && context.getAuthorizedScopes().contains(OidcScopes.EMAIL)) {
                context.getClaims().claim("email", account.getEmail());
            }
        };
    }

}
