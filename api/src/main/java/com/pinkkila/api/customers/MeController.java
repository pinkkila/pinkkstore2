package com.pinkkila.api.customers;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in customer. The storefront calls it first after sign-in, so it's usually the request that creates the
 * customer (ADR 0010).
 */
@RestController
@RequiredArgsConstructor
class MeController {

    private final CustomerService customerService;

    /**
     * {@code { id, email }}. Requires the {@code store} scope and the {@code CUSTOMER} role ({@code SecurityConfig}).
     */
    @GetMapping("/store/me")
    CustomerResponse me(@CurrentCustomer CustomerId customerId) {
        return customerService.findCustomer(customerId);
    }

}
