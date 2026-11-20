package com.pinkkila.authserver.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.pinkkila.authserver.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

/**
 * Signs tokens with a key pair loaded from configuration instead of one generated at startup. A generated key would
 * change on every restart, and every access token signed before the restart would stop verifying.
 */
@Configuration(proxyBeanMethods = false)
class SigningKeyConfig {

    @Bean
    JWKSource<SecurityContext> jwkSource(AppProperties app) {
        return new ImmutableJWKSet<>(new JWKSet(loadRsaKey(app.signingKey())));
    }

    static RSAKey loadRsaKey(AppProperties.SigningKey signingKey) {
        RSAPrivateKey privateKey = read(signingKey.privateKey(), RsaKeyConverters.pkcs8());
        RSAPublicKey publicKey = read(signingKey.publicKey(), RsaKeyConverters.x509());
        if (!privateKey.getModulus().equals(publicKey.getModulus())) {
            throw new IllegalStateException("The signing key's private and public key files don't belong together: "
                    + signingKey.privateKey().getDescription() + " and " + signingKey.publicKey().getDescription());
        }
        return new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(signingKey.keyId())
                .build();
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
