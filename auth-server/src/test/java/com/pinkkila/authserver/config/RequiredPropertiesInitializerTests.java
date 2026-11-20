package com.pinkkila.authserver.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MissingRequiredPropertiesException;
import org.springframework.core.env.StandardEnvironment;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Required properties initializer")
class RequiredPropertiesInitializerTests {

    // A variable name that is never set, so the placeholder can't be resolved
    private static final String UNSET_PLACEHOLDER = "${PINKKSTORE_TEST_UNSET_VARIABLE}";

    @Test
    @DisplayName("Should fail with the prod profile when a required value is an unresolvable placeholder")
    void prod_UnresolvablePlaceholder_Fails() {
        Map<String, Object> properties = allRequiredProperties();
        properties.put("spring.security.oauth2.authorizationserver.issuer", UNSET_PLACEHOLDER);
        StandardEnvironment environment = initialize(properties, "prod");

        assertThatThrownBy(environment::validateRequiredProperties)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PINKKSTORE_TEST_UNSET_VARIABLE");
    }

    @Test
    @DisplayName("Should fail with the prod profile when a required value is missing")
    void prod_MissingValue_Fails() {
        Map<String, Object> properties = allRequiredProperties();
        properties.remove("spring.datasource.url");
        StandardEnvironment environment = initialize(properties, "prod");

        assertThatThrownBy(environment::validateRequiredProperties)
                .isInstanceOf(MissingRequiredPropertiesException.class)
                .hasMessageContaining("spring.datasource.url");
    }

    @Test
    @DisplayName("Should pass with the prod profile when every required value is set")
    void prod_AllValuesSet_Passes() {
        StandardEnvironment environment = initialize(allRequiredProperties(), "prod");

        assertThatCode(environment::validateRequiredProperties).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should require nothing without the prod profile")
    void dev_UnresolvablePlaceholder_Passes() {
        StandardEnvironment environment =
                initialize(Map.of("spring.security.oauth2.authorizationserver.issuer", UNSET_PLACEHOLDER), "dev");

        assertThatCode(environment::validateRequiredProperties).doesNotThrowAnyException();
    }

    private static Map<String, Object> allRequiredProperties() {
        Map<String, Object> properties = new HashMap<>();
        for (String key : RequiredPropertiesInitializer.REQUIRED_IN_PROD) {
            properties.put(key, "value-for-" + key);
        }
        return properties;
    }

    private static StandardEnvironment initialize(Map<String, Object> properties, String... activeProfiles) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        environment.setActiveProfiles(activeProfiles);
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            context.setEnvironment(environment);
            new RequiredPropertiesInitializer().initialize(context);
        }
        return environment;
    }

}
