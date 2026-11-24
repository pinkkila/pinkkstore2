package com.pinkkila.api.shared.security;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Test-only endpoints, one under each security rule, so the rules can be tested before the real endpoints exist.
 * <p>
 * {@link TestComponent @TestComponent} keeps it out of component scanning: only tests that import it get it.
 */
@TestComponent
@RestController
class SecurityProbeController {

    @GetMapping("/store/products/probe")
    String publicProducts() {
        return "public";
    }

    @PostMapping("/store/products/probe")
    String changeProducts() {
        return "changed";
    }

    // A mistake on purpose: @CurrentUser on an endpoint that doesn't require a token
    @GetMapping("/store/products/probe/current-user")
    UserId currentUserOnPublicEndpoint(@CurrentUser UserId userId) {
        return userId;
    }

    @GetMapping("/store/probe")
    Map<String, UserId> customer(@CurrentUser UserId userId) {
        return Map.of("userId", userId);
    }

    @GetMapping("/crm/probe")
    String crm() {
        return "crm";
    }

    @GetMapping("/other/probe")
    String other() {
        return "other";
    }

}
