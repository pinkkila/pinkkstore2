package com.pinkkila.authserver.config;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Stops startup when the {@code prod} profile is active and a value that must come from the environment is missing.
 * <p>
 * {@code application-prod.yaml} lists these values as placeholders without defaults, e.g. {@code ${AUTH_ISSUER}}.
 * Spring Boot's configuration binder doesn't fail on a placeholder it can't resolve: it keeps the literal text.
 * Marking the keys as required makes Spring check them at the start of the context refresh, before any bean is
 * created, so a misconfigured deploy fails with a message that names the missing value.
 */
public class RequiredPropertiesInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String STORE_BFF = "spring.security.oauth2.authorizationserver.client.store-bff.registration.";

    static final String[] REQUIRED_IN_PROD = {
            "spring.datasource.url",
            "spring.datasource.username",
            "spring.datasource.password",
            "spring.security.oauth2.authorizationserver.issuer",
            STORE_BFF + "client-secret",
            STORE_BFF + "redirect-uris[0]",
            STORE_BFF + "post-logout-redirect-uris[0]",
            "app.signing-key.key-id",
            "app.signing-key.private-key",
            "app.signing-key.public-key"
    };

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        ConfigurableEnvironment environment = context.getEnvironment();
        if (environment.matchesProfiles("prod")) {
            environment.setRequiredProperties(REQUIRED_IN_PROD);
        }
    }

}
