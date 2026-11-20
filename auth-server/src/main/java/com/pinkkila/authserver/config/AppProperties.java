package com.pinkkila.authserver.config;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.time.Duration;
import java.util.List;

/**
 * The application's own settings under {@code app.*}.
 *
 * @param apiAudience          the {@code aud} claim of access tokens, which the api checks
 * @param signingKeys          the RSA keys that tokens are signed with and that the JWKS endpoint publishes
 * @param authorizationCleanup when and how stored authorizations are deleted after their tokens expire
 */
@ConfigurationProperties("app")
public record AppProperties(String apiAudience, SigningKeys signingKeys, AuthorizationCleanup authorizationCleanup) {

    /**
     * The signing key ring (ADR 0005). New tokens are signed with the active key only. The JWKS endpoint publishes
     * every key, so tokens signed with a previous key still verify, and a new key is known before it starts signing.
     *
     * @param activeKeyId the {@code keyId} of the key that signs new tokens
     * @param keys        every published key: the active one, a new one that will become active, and retired ones
     */
    public record SigningKeys(@Nullable String activeKeyId, @Nullable List<SigningKey> keys) {
    }

    /**
     * Each key is read from a resource location: {@code file:}, {@code classpath:}, or {@code base64:} followed by
     * the base64-encoded PEM file.
     *
     * @param keyId      the {@code kid} that tokens and the JWKS endpoint show for this key. Never reuse an id for a
     *                   different key: verifiers cache keys by id and wouldn't fetch the new one.
     * @param privateKey a PKCS#8 PEM file ({@code BEGIN PRIVATE KEY}). The active key needs one. Leave it out for a
     *                   retired key, and delete the retired private key from the secret store.
     * @param publicKey  an X.509 PEM file ({@code BEGIN PUBLIC KEY})
     */
    public record SigningKey(@Nullable String keyId, @Nullable Resource privateKey, @Nullable Resource publicKey) {
    }

    /**
     * @param cron      when the cleanup job runs, as a Spring cron expression ({@code -} turns it off). The
     *                  {@code @Scheduled} annotation reads it through a placeholder.
     * @param retention how long a row is kept after its last token expired
     */
    public record AuthorizationCleanup(String cron, Duration retention) {
    }

}
