package com.pinkkila.authserver.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

/**
 * Logs user logins. Never logs the typed email or password: a failed login's "username" is whatever was typed, which
 * can be a password typed into the wrong field.
 * <p>
 * OAuth clients authenticating at the token endpoint publish the same events, so only form logins
 * ({@link UsernamePasswordAuthenticationToken}) are logged here.
 */
@Slf4j
@Component
class SecurityEventLogger {

    @EventListener
    void onSuccess(AuthenticationSuccessEvent event) {
        if (event.getAuthentication() instanceof UsernamePasswordAuthenticationToken authentication) {
            // The name is the user's UUID, not the email (see AccountUserDetailsService)
            log.info("Login succeeded: userId={}, ip={}", authentication.getName(), remoteAddress(authentication));
        }
    }

    @EventListener
    void onFailure(AbstractAuthenticationFailureEvent event) {
        if (event.getAuthentication() instanceof UsernamePasswordAuthenticationToken authentication) {
            log.warn("Login failed: reason={}, ip={}", event.getException().getClass().getSimpleName(),
                    remoteAddress(authentication));
        }
    }

    private static String remoteAddress(Authentication authentication) {
        return authentication.getDetails() instanceof WebAuthenticationDetails details
                ? details.getRemoteAddress()
                : "unknown";
    }

}
