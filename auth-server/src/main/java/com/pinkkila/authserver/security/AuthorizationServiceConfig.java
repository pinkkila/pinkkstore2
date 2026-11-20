package com.pinkkila.authserver.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

/**
 * Stores OAuth authorizations (authorization codes, access and refresh tokens) in the {@code oauth2_authorization}
 * table, so a restart or a deploy doesn't sign everyone out. The default in-memory service loses them.
 */
@Configuration(proxyBeanMethods = false)
class AuthorizationServiceConfig {

    @Bean
    OAuth2AuthorizationService authorizationService(JdbcOperations jdbcOperations,
                                                    RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationService(jdbcOperations, registeredClientRepository);
    }

}
