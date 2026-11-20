package com.pinkkila.authserver.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on {@code @Scheduled} methods, such as the cleanup of expired authorizations. It's a separate class rather
 * than an annotation on the application class, so test slices like {@code @DataJdbcTest} don't start the scheduler.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {
}
