package com.pinkkila.api.shared.security;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.nimbusds.jwt.JWTClaimsSet;
import com.pinkkila.api.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import org.wiremock.spring.InjectWireMock;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Really signed tokens through the full filter chain, with Spring Boot's own decoder. This covers what the
 * {@code jwt()} post-processor skips: the signature, {@code iss}, {@code aud}, {@code exp}, and the authorities
 * converter wired into the chain.
 * <p>
 * WireMock stands in for the auth-server. {@code issuer-uri} points at it, so the decoder finds the keys the same way
 * as in production: the discovery document first, then the JWK set it names.
 */
@IntegrationTest
@EnableWireMock(@ConfigureWireMock(name = "auth-server",
        baseUrlProperties = "spring.security.oauth2.resourceserver.jwt.issuer-uri"))
@Import(SecurityProbeController.class)
@DisplayName("JWT validation")
class JwtValidationTests {

    private final UserId userId = new UserId(UUID.randomUUID());

    @Autowired
    private MockMvc mockMvc;

    @InjectWireMock("auth-server")
    private WireMockServer authServer;

    // The WireMock URL. The discovery document must name exactly the configured issuer.
    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    private String issuer;

    @BeforeEach
    void stubAuthServer() {
        authServer.stubFor(WireMock.get("/.well-known/openid-configuration").willReturn(okJson("""
                {"issuer": "%s", "jwks_uri": "%s/oauth2/jwks"}
                """.formatted(issuer, issuer))));
        authServer.stubFor(WireMock.get("/oauth2/jwks").willReturn(okJson(SignedTokens.jwkSet())));
    }

    @Test
    @DisplayName("Should accept a customer token signed by the auth-server")
    void validToken_Returns200() throws Exception {
        String token = SignedTokens.sign(SignedTokens.customerClaims(issuer, userId));

        getStore(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()));
    }

    @Test
    @DisplayName("Should reject a token signed with another key, even with the auth-server's key id")
    void untrustedKey_Returns401() throws Exception {
        String token = SignedTokens.signWithUntrustedKey(SignedTokens.customerClaims(issuer, userId));

        expectInvalidToken(getStore(token));
    }

    @Test
    @DisplayName("Should reject a token from another issuer, even when it's signed with a trusted key")
    void otherIssuer_Returns401() throws Exception {
        String token = SignedTokens.sign(SignedTokens.customerClaims("http://other-issuer.example", userId));

        expectInvalidToken(getStore(token));
    }

    @Test
    @DisplayName("Should reject a token meant for another audience, such as an ID token for the BFF")
    void otherAudience_Returns401() throws Exception {
        String token = SignedTokens.sign(SignedTokens.customerClaims(issuer, userId).audience(List.of("store-bff")));

        expectInvalidToken(getStore(token));
    }

    @Test
    @DisplayName("Should reject a token without an audience")
    void noAudience_Returns401() throws Exception {
        String token = SignedTokens.sign(SignedTokens.customerClaims(issuer, userId).audience((String) null));

        expectInvalidToken(getStore(token));
    }

    @Test
    @DisplayName("Should reject an expired token")
    void expiredToken_Returns401() throws Exception {
        // More than Spring's 60 seconds of allowed clock skew in the past
        Instant issuedAt = Instant.now().minus(Duration.ofMinutes(10));
        JWTClaimsSet.Builder claims = SignedTokens.customerClaims(issuer, userId)
                .issueTime(Date.from(issuedAt))
                .notBeforeTime(Date.from(issuedAt))
                .expirationTime(Date.from(issuedAt.plus(Duration.ofMinutes(5))));

        expectInvalidToken(getStore(SignedTokens.sign(claims)));
    }

    private ResultActions getStore(String token) throws Exception {
        return mockMvc.perform(get("/store/probe").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static void expectInvalidToken(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_token\"")))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("A valid bearer token is required."));
    }

}
