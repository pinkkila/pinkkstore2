package com.pinkkila.api.shared;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/**
 * Turns on Spring Framework 7's {@code @Retryable} (and {@code @ConcurrencyLimit}) for the whole api. Spring Boot
 * 4.1 doesn't enable it by itself.
 * <p>
 * With {@code @Transactional} on the same method, the retry wraps the transaction, so each attempt runs in a new
 * one. The wallet relies on that.
 */
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
class ResilienceConfig {
}
