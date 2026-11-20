package com.pinkkila.authserver.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.time.Duration;

/**
 * The application's own settings under {@code app.*}.
 *
 * @param apiAudience          the {@code aud} claim of access tokens, which the api checks
 * @param signingKey           the RSA key pair that tokens are signed with
 * @param authorizationCleanup when and how stored authorizations are deleted after their tokens expire
 */
@ConfigurationProperties("app")
public record AppProperties(String apiAudience, SigningKey signingKey, AuthorizationCleanup authorizationCleanup) {

    /**
     * @param keyId      the {@code kid} that tokens and the JWKS endpoint show for this key
     * @param privateKey a PKCS#8 PEM file ({@code BEGIN PRIVATE KEY})
     * @param publicKey  an X.509 PEM file ({@code BEGIN PUBLIC KEY})
     */
    public record SigningKey(String keyId, Resource privateKey, Resource publicKey) {
    }

    /**
     * @param cron      when the cleanup job runs, as a Spring cron expression ({@code -} turns it off). The
     *                  {@code @Scheduled} annotation reads it through a placeholder.
     * @param retention how long a row is kept after its last token expired
     */
    public record AuthorizationCleanup(String cron, Duration retention) {
    }

}
