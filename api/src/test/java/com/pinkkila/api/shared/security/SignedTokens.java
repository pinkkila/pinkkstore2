package com.pinkkila.api.shared.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Really signed access tokens for {@link JwtValidationTests}, and the JWK set that WireMock publishes in place of
 * auth-server's {@code /oauth2/jwks}.
 */
final class SignedTokens {

    private static final String KEY_ID = "test-key";

    /** Published in the JWK set, like auth-server's active key. */
    private static final RSAKey TRUSTED_KEY = generateKey();

    /** Same key id, different key: a token from someone who doesn't have auth-server's private key. */
    private static final RSAKey UNTRUSTED_KEY = generateKey();

    private SignedTokens() {
    }

    static String jwkSet() {
        return new JWKSet(TRUSTED_KEY.toPublicJWK()).toString();
    }

    /** The claims of a customer's access token, with the same shape as auth-server's. Valid for 5 minutes. */
    static JWTClaimsSet.Builder customerClaims(String issuer, UserId userId) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(userId.toString())
                .audience(List.of("pinkkstore-api"))
                .claim("scope", TestTokens.STORE_SCOPES)
                .claim("roles", List.of("CUSTOMER"))
                .claim("email", "customer@example.com")
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plus(Duration.ofMinutes(5))))
                .jwtID(UUID.randomUUID().toString());
    }

    static String sign(JWTClaimsSet.Builder claims) {
        return sign(claims.build(), TRUSTED_KEY);
    }

    static String signWithUntrustedKey(JWTClaimsSet.Builder claims) {
        return sign(claims.build(), UNTRUSTED_KEY);
    }

    private static String sign(JWTClaimsSet claims, RSAKey key) {
        // Only alg and kid, like auth-server's tokens: Spring Authorization Server sets no typ header
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(key.getKeyID())
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException("Couldn't sign the test token", e);
        }
        return jwt.serialize();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048)
                    .keyID(KEY_ID)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("Couldn't generate the test key", e);
        }
    }

}
