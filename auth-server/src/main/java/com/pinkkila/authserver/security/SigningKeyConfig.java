package com.pinkkila.authserver.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.pinkkila.authserver.config.AppProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads the signing key ring from configuration (ADR 0005). The JWKS endpoint publishes the public part of every
 * key, and new tokens are signed with the active key only.
 * <p>
 * The keys come from configuration instead of being generated at startup. A generated key would change on every
 * restart, and every access token signed before the restart would stop verifying.
 */
@Configuration(proxyBeanMethods = false)
class SigningKeyConfig {

    /**
     * Used by the JWKS endpoint (which publishes the public parts), by the encoder below and by the auth server's own
     * token decoder, which picks the key by the token's {@code kid}.
     */
    @Bean
    JWKSource<SecurityContext> jwkSource(AppProperties app) {
        return new ImmutableJWKSet<>(loadKeyRing(app.signingKeys()));
    }

    /**
     * Spring's default encoder refuses to sign when the key set holds more than one RSA key, so this one picks the
     * active key. The encoder also puts the key's id into the token's {@code kid} header.
     */
    @Bean
    JwtEncoder jwtEncoder(JWKSource<SecurityContext> jwkSource, AppProperties app) {
        return activeKeyEncoder(jwkSource, app.signingKeys().activeKeyId());
    }

    static NimbusJwtEncoder activeKeyEncoder(JWKSource<SecurityContext> jwkSource, String activeKeyId) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(jwkSource);
        encoder.setJwkSelector(candidates -> candidates.stream()
                .filter(jwk -> activeKeyId.equals(jwk.getKeyID()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "The active signing key " + activeKeyId + " isn't among the signing keys")));
        return encoder;
    }

    /**
     * Loads and checks every configured key. Startup fails with a message that says what to fix when the ring isn't
     * usable.
     */
    static JWKSet loadKeyRing(AppProperties.@Nullable SigningKeys signingKeys) {
        String activeKeyId = signingKeys != null ? signingKeys.activeKeyId() : null;
        List<AppProperties.SigningKey> keys = signingKeys != null && signingKeys.keys() != null
                ? signingKeys.keys() : List.of();
        if (keys.isEmpty()) {
            throw new IllegalStateException("No signing keys configured. Set app.signing-keys.keys. For local "
                    + "development, run auth-server/scripts/generate-dev-keys.sh.");
        }
        if (!StringUtils.hasText(activeKeyId)) {
            throw new IllegalStateException("No active signing key. Set app.signing-keys.active-key-id.");
        }

        Set<String> keyIds = new HashSet<>();
        List<JWK> jwks = new ArrayList<>();
        for (AppProperties.SigningKey key : keys) {
            if (!StringUtils.hasText(key.keyId())) {
                throw new IllegalStateException("Every signing key needs a key-id.");
            }
            if (!keyIds.add(key.keyId())) {
                throw new IllegalStateException("Signing key id " + key.keyId() + " is used more than once. "
                        + "A key id must never be reused for a different key.");
            }
            jwks.add(loadRsaKey(key));
        }

        JWK activeKey = jwks.stream().filter(jwk -> activeKeyId.equals(jwk.getKeyID())).findFirst()
                .orElseThrow(() -> new IllegalStateException("The active signing key " + activeKeyId
                        + " isn't in app.signing-keys.keys."));
        if (!activeKey.isPrivate()) {
            throw new IllegalStateException("The active signing key " + activeKeyId + " has no private-key.");
        }
        return new JWKSet(jwks);
    }

    /**
     * Loads one key. A key without a private key can still be published, for example a retired key that tokens
     * signed before the switch are verified with.
     */
    static RSAKey loadRsaKey(AppProperties.SigningKey key) {
        if (key.publicKey() == null) {
            throw new IllegalStateException("Signing key " + key.keyId() + " has no public-key.");
        }
        RSAPublicKey publicKey = read(key.publicKey(), RsaKeyConverters.x509());
        RSAKey.Builder builder = new RSAKey.Builder(publicKey).keyID(key.keyId());
        if (key.privateKey() != null) {
            RSAPrivateKey privateKey = read(key.privateKey(), RsaKeyConverters.pkcs8());
            if (!privateKey.getModulus().equals(publicKey.getModulus())) {
                throw new IllegalStateException("The private and public key of signing key " + key.keyId()
                        + " don't belong together: " + key.privateKey().getDescription() + " and "
                        + key.publicKey().getDescription());
            }
            builder.privateKey(privateKey);
        }
        return builder.build();
    }

    private static <T> T read(Resource resource, Converter<InputStream, T> converter) {
        if (!resource.exists()) {
            throw new IllegalStateException("Signing key file not found: " + resource.getDescription()
                    + ". For local development, run auth-server/scripts/generate-dev-keys.sh.");
        }
        try (InputStream inputStream = resource.getInputStream()) {
            return converter.convert(inputStream);
        } catch (IOException ex) {
            throw new UncheckedIOException("Can't read signing key file " + resource.getDescription(), ex);
        }
    }

}
