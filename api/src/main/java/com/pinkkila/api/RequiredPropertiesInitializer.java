package com.pinkkila.api;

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
 * <p>
 * It lives in the root package, next to {@link ApiApplication}, because it's startup code and not part of any
 * Spring Modulith module.
 */
public class RequiredPropertiesInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    static final String[] REQUIRED_IN_PROD = {
            "spring.datasource.url",
            "spring.datasource.username",
            "spring.datasource.password",
            "spring.security.oauth2.resourceserver.jwt.issuer-uri"
    };

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        ConfigurableEnvironment environment = context.getEnvironment();
        if (environment.matchesProfiles("prod")) {
            environment.setRequiredProperties(REQUIRED_IN_PROD);
        }
    }

}
