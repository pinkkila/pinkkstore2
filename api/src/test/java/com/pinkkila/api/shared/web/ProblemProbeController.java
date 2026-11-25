package com.pinkkila.api.shared.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only endpoints that fail in each way the api answers with Problem Details. The api has no request bodies or
 * validated parameters yet, so the validation cases are tested here.
 * <p>
 * The GET endpoints are under the public {@code /store/products/**}. The POST endpoint is under {@code /store/**} and
 * needs a customer token.
 */
@TestComponent
@RestController
class ProblemProbeController {

    record ProbeRequest(@NotBlank String name, @Positive int quantity) {
    }

    @GetMapping("/store/products/problem-probe/conflict")
    String conflict() {
        throw new OptimisticLockingFailureException("Retries ran out");
    }

    @GetMapping("/store/products/problem-probe/params")
    int params(@RequestParam @Positive int quantity) {
        return quantity;
    }

    @PostMapping("/store/problem-probe/body")
    ProbeRequest body(@RequestBody @Valid ProbeRequest request) {
        return request;
    }

    @GetMapping("/store/products/problem-probe/unexpected")
    String unexpected() {
        throw new IllegalStateException("Secret internals: password=hunter2");
    }

}
