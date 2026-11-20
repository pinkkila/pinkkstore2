package com.pinkkila.authserver.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.pinkkila.authserver.config.AppProperties;
import com.pinkkila.authserver.config.AppProperties.SigningKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Signing keys")
class SigningKeyConfigTests {

    private static final Resource KEY_1_PRIVATE = new ClassPathResource("keys/test-only-1.pem");
    private static final Resource KEY_1_PUBLIC = new ClassPathResource("keys/test-only-1.pub.pem");
    private static final Resource KEY_2_PRIVATE = new ClassPathResource("keys/test-only-2.pem");
    private static final Resource KEY_2_PUBLIC = new ClassPathResource("keys/test-only-2.pub.pem");

    private static final SigningKey KEY_1 = new SigningKey("test-1", KEY_1_PRIVATE, KEY_1_PUBLIC);
    private static final SigningKey KEY_2 = new SigningKey("test-2", KEY_2_PRIVATE, KEY_2_PUBLIC);
    private static final SigningKey KEY_1_RETIRED = new SigningKey("test-1", null, KEY_1_PUBLIC);

    // Loading the ring

    @Test
    @DisplayName("Should load every key, and keep the private key only where one is configured")
    void loadKeyRing_LoadsEveryKey() {
        JWKSet ring = SigningKeyConfig.loadKeyRing(ring("test-2", KEY_1_RETIRED, KEY_2));

        assertThat(ring.getKeys()).extracting(JWK::getKeyID).containsExactly("test-1", "test-2");
        assertThat(ring.getKeyByKeyId("test-1").isPrivate()).isFalse();
        assertThat(ring.getKeyByKeyId("test-2").isPrivate()).isTrue();
    }

    @Test
    @DisplayName("Should fail when no keys are configured")
    void loadKeyRing_NoKeys_Fails() {
        assertThatThrownBy(() -> SigningKeyConfig.loadKeyRing(new AppProperties.SigningKeys("test-1", List.of())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No signing keys configured");
    }

    @Test
    @DisplayName("Should fail when no active key is set")
    void loadKeyRing_NoActiveKeyId_Fails() {
        assertThatThrownBy(() -> SigningKeyConfig.loadKeyRing(ring("", KEY_1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.signing-keys.active-key-id");
    }

    @Test
    @DisplayName("Should fail when the active key isn't one of the keys")
    void loadKeyRing_UnknownActiveKeyId_Fails() {
        assertThatThrownBy(() -> SigningKeyConfig.loadKeyRing(ring("test-3", KEY_1, KEY_2)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test-3 isn't in app.signing-keys.keys");
    }

    @Test
    @DisplayName("Should fail when the active key has no private key, because it couldn't sign")
    void loadKeyRing_ActiveKeyWithoutPrivateKey_Fails() {
        assertThatThrownBy(() -> SigningKeyConfig.loadKeyRing(ring("test-1", KEY_1_RETIRED, KEY_2)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test-1 has no private-key");
    }

    @Test
    @DisplayName("Should fail when a key id is used twice, because verifiers cache keys by id")
    void loadKeyRing_DuplicateKeyId_Fails() {
        SigningKey key2WithKey1Id = new SigningKey("test-1", KEY_2_PRIVATE, KEY_2_PUBLIC);

        assertThatThrownBy(() -> SigningKeyConfig.loadKeyRing(ring("test-1", KEY_1, key2WithKey1Id)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("used more than once");
    }

    @Test
    @DisplayName("Should fail with a hint about the script when a key file is missing")
    void loadRsaKey_MissingFile_FailsWithHint(@TempDir Path directory) {
        Resource missing = new FileSystemResource(directory.resolve("missing.pem"));

        assertThatThrownBy(() -> SigningKeyConfig.loadRsaKey(new SigningKey("test-1", missing, KEY_1_PUBLIC)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not found")
                .hasMessageContaining("generate-dev-keys.sh");
    }

    @Test
    @DisplayName("Should fail when the private and public key files are from different key pairs")
    void loadRsaKey_MismatchedFiles_Fails(@TempDir Path directory) throws Exception {
        Resource otherPublicKey = writeOtherPublicKey(directory.resolve("other.pub.pem"));

        assertThatThrownBy(() -> SigningKeyConfig.loadRsaKey(new SigningKey("test-1", KEY_1_PRIVATE, otherPublicKey)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("don't belong together");
    }

    // Signing and verifying

    @Test
    @DisplayName("Should show why the encoder needs a selector: Spring's default refuses to sign with two keys")
    void defaultEncoder_TwoKeys_RefusesToSign() {
        var defaultEncoder = new NimbusJwtEncoder(source(ring("test-1", KEY_1, KEY_2)));

        assertThatThrownBy(() -> sign(defaultEncoder))
                .hasMessageContaining("multiple");
    }

    @Test
    @DisplayName("Should sign only with the active key, even when another key also has a private key")
    void activeKeyEncoder_SignsWithActiveKey() {
        JWKSource<SecurityContext> source = source(ring("test-1", KEY_1, KEY_2));

        Jwt token = sign(SigningKeyConfig.activeKeyEncoder(source, "test-1"));

        assertThat(token.getHeaders()).containsEntry("kid", "test-1");
        assertThat(decoder(source).decode(token.getTokenValue()).getSubject()).isEqualTo("user");
    }

    @Test
    @DisplayName("Should still verify a token signed before the switch, because the retired key stays published")
    void rotation_TokenSignedBeforeSwitch_StillVerifies() {
        // Step 1 of a rotation: test-2 is published, test-1 still signs
        JWKSource<SecurityContext> beforeSwitch = source(ring("test-1", KEY_1, KEY_2));
        Jwt oldToken = sign(SigningKeyConfig.activeKeyEncoder(beforeSwitch, "test-1"));

        // Step 2: test-2 signs, test-1 is retired: published without its private key
        JWKSource<SecurityContext> afterSwitch = source(ring("test-2", KEY_1_RETIRED, KEY_2));
        Jwt newToken = sign(SigningKeyConfig.activeKeyEncoder(afterSwitch, "test-2"));

        assertThat(newToken.getHeaders()).containsEntry("kid", "test-2");
        assertThat(decoder(afterSwitch).decode(oldToken.getTokenValue()).getSubject()).isEqualTo("user");
        assertThat(decoder(afterSwitch).decode(newToken.getTokenValue()).getSubject()).isEqualTo("user");
    }

    @Test
    @DisplayName("Should reject a token signed with a key the verifier doesn't have, which is why a new key is published before it signs")
    void rotation_KeyNotYetPublished_IsRejected() {
        JWKSource<SecurityContext> onlyKey1 = source(ring("test-1", KEY_1));
        Jwt tokenFromKey2 = sign(SigningKeyConfig.activeKeyEncoder(source(ring("test-2", KEY_2)), "test-2"));

        assertThatThrownBy(() -> decoder(onlyKey1).decode(tokenFromKey2.getTokenValue()))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("Should verify a token signed before a restart, because the keys are loaded again from the same files")
    void restart_TokenSignedBefore_StillVerifies() {
        Jwt token = sign(SigningKeyConfig.activeKeyEncoder(source(ring("test-1", KEY_1)), "test-1"));

        JWKSource<SecurityContext> afterRestart = source(ring("test-1", KEY_1));

        assertThat(decoder(afterRestart).decode(token.getTokenValue()).getSubject()).isEqualTo("user");
    }

    private static AppProperties.SigningKeys ring(String activeKeyId, SigningKey... keys) {
        return new AppProperties.SigningKeys(activeKeyId, List.of(keys));
    }

    private static JWKSource<SecurityContext> source(AppProperties.SigningKeys ring) {
        return new ImmutableJWKSet<>(SigningKeyConfig.loadKeyRing(ring));
    }

    private static Jwt sign(NimbusJwtEncoder encoder) {
        return encoder.encode(JwtEncoderParameters.from(JwtClaimsSet.builder().subject("user").build()));
    }

    /**
     * Picks the key by the token's {@code kid} from the published keys, like the api does with the JWKS endpoint.
     */
    private static NimbusJwtDecoder decoder(JWKSource<SecurityContext> publishedKeys) {
        return NimbusJwtDecoder.withJwkSource(publishedKeys).build();
    }

    private static Resource writeOtherPublicKey(Path file) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes())
                .encodeToString(generator.generateKeyPair().getPublic().getEncoded());
        Files.writeString(file, "-----BEGIN PUBLIC KEY-----\n" + base64 + "\n-----END PUBLIC KEY-----\n");
        return new FileSystemResource(file);
    }

}
