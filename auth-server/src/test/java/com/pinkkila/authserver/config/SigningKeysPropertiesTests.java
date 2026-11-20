package com.pinkkila.authserver.config;

import com.pinkkila.authserver.config.AppProperties.SigningKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.logging.LoggingApplicationListener;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.Base64;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Binds {@code app.signing-keys} the way the application does: from {@code application.yaml}, the profile's file and
 * environment variables. Only the properties are bound, so no database or web server is needed.
 */
@DisplayName("Signing key configuration")
class SigningKeysPropertiesTests {

    @Test
    @DisplayName("Should use the development key from application.yaml when no profile is active")
    void noProfile_UsesDevelopmentKey() {
        AppProperties.SigningKeys signingKeys = bind(Map.of());

        assertThat(signingKeys.activeKeyId()).isEqualTo("dev-1");
        assertThat(signingKeys.keys()).singleElement().satisfies(key -> {
            assertThat(key.keyId()).isEqualTo("dev-1");
            assertThat(key.privateKey().getDescription()).contains(".local/keys/dev-1.pem");
        });
    }

    @Test
    @DisplayName("Should not fall back to the development key with the prod profile")
    void prod_WithoutEnvironmentVariables_HasNoKeys() {
        AppProperties.SigningKeys signingKeys = bind(Map.of(), "prod");

        assertThat(signingKeys.activeKeyId()).isNullOrEmpty();
        assertThat(signingKeys.keys()).isNullOrEmpty();
    }

    @Test
    @DisplayName("Should read the prod key ring from indexed environment variables, with keys as base64 or file locations")
    void prod_ReadsKeyRingFromEnvironmentVariables() throws Exception {
        String publicKeyPem = new ClassPathResource("keys/test-only-2.pub.pem").getContentAsString(UTF_8);
        Map<String, Object> environmentVariables = Map.of(
                "APP_SIGNINGKEYS_ACTIVEKEYID", "2026-11",
                "APP_SIGNINGKEYS_KEYS_0_KEYID", "2026-05",
                "APP_SIGNINGKEYS_KEYS_0_PUBLICKEY", "file:/run/secrets/2026-05.pub.pem",
                "APP_SIGNINGKEYS_KEYS_1_KEYID", "2026-11",
                "APP_SIGNINGKEYS_KEYS_1_PRIVATEKEY", "file:/run/secrets/2026-11.pem",
                "APP_SIGNINGKEYS_KEYS_1_PUBLICKEY", "base64:" + Base64.getEncoder().encodeToString(publicKeyPem.getBytes(UTF_8)));

        AppProperties.SigningKeys signingKeys = bind(environmentVariables, "prod");

        assertThat(signingKeys.activeKeyId()).isEqualTo("2026-11");
        assertThat(signingKeys.keys()).extracting(SigningKey::keyId).containsExactly("2026-05", "2026-11");
        assertThat(signingKeys.keys().get(0).privateKey()).isNull();
        assertThat(signingKeys.keys().get(1).privateKey().getDescription()).contains("/run/secrets/2026-11.pem");
        assertThat(signingKeys.keys().get(1).publicKey().getContentAsString(UTF_8)).isEqualTo(publicKeyPem);
    }

    private static AppProperties.SigningKeys bind(Map<String, Object> environmentVariables, String... profiles) {
        // Replaces the real environment variables, so only the given ones are visible
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        environmentVariables));
        SpringApplication application = new SpringApplicationBuilder(PropertiesOnly.class)
                .web(WebApplicationType.NONE)
                .bannerMode(Banner.Mode.OFF)
                .logStartupInfo(false)
                .environment(environment)
                .profiles(profiles)
                .build();
        // The prod profile switches console logging to JSON. Logging is shared by the whole test JVM, so this
        // application doesn't configure it.
        application.setListeners(application.getListeners().stream()
                .filter(listener -> !(listener instanceof LoggingApplicationListener))
                .toList());
        try (ConfigurableApplicationContext context = application.run()) {
            return context.getBean(AppProperties.class).signingKeys();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AppProperties.class)
    static class PropertiesOnly {
    }

}
