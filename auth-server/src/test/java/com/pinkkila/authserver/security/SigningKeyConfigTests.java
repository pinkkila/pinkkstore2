package com.pinkkila.authserver.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.pinkkila.authserver.config.AppProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Signing key")
class SigningKeyConfigTests {

    private static final Resource TEST_PRIVATE_KEY = new ClassPathResource("keys/test-only-signing-key.pem");
    private static final Resource TEST_PUBLIC_KEY = new ClassPathResource("keys/test-only-signing-key.pub.pem");

    @Test
    @DisplayName("Should load the key pair from PEM files with the configured key id")
    void loadRsaKey_LoadsPairWithKeyId() {
        RSAKey key = SigningKeyConfig.loadRsaKey(signingKey(TEST_PRIVATE_KEY, TEST_PUBLIC_KEY));

        assertThat(key.getKeyID()).isEqualTo("test-1");
        assertThat(key.isPrivate()).isTrue();
    }

    @Test
    @DisplayName("Should verify a token signed before a restart, because the key is loaded again from the same files")
    void tokenSignedBeforeRestart_VerifiesAfterRestart() throws Exception {
        RSAKey keyBeforeRestart = SigningKeyConfig.loadRsaKey(signingKey(TEST_PRIVATE_KEY, TEST_PUBLIC_KEY));
        String token = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keyBeforeRestart)))
                .encode(JwtEncoderParameters.from(JwtClaimsSet.builder().subject("user").build()))
                .getTokenValue();

        RSAKey keyAfterRestart = SigningKeyConfig.loadRsaKey(signingKey(TEST_PRIVATE_KEY, TEST_PUBLIC_KEY));
        Jwt verified = NimbusJwtDecoder.withPublicKey(keyAfterRestart.toRSAPublicKey()).build().decode(token);

        assertThat(verified.getSubject()).isEqualTo("user");
        assertThat(verified.getHeaders()).containsEntry("kid", "test-1");
    }

    @Test
    @DisplayName("Should fail with a hint about the script when a key file is missing")
    void loadRsaKey_MissingFile_FailsWithHint(@TempDir Path directory) {
        Resource missing = new FileSystemResource(directory.resolve("missing.pem"));

        assertThatThrownBy(() -> SigningKeyConfig.loadRsaKey(signingKey(missing, TEST_PUBLIC_KEY)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not found")
                .hasMessageContaining("generate-dev-keys.sh");
    }

    @Test
    @DisplayName("Should fail when the private and public key files are from different key pairs")
    void loadRsaKey_MismatchedFiles_Fails(@TempDir Path directory) throws Exception {
        Resource otherPublicKey = writeOtherPublicKey(directory.resolve("other.pub.pem"));

        assertThatThrownBy(() -> SigningKeyConfig.loadRsaKey(signingKey(TEST_PRIVATE_KEY, otherPublicKey)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("don't belong together");
    }

    private static AppProperties.SigningKey signingKey(Resource privateKey, Resource publicKey) {
        return new AppProperties.SigningKey("test-1", privateKey, publicKey);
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
