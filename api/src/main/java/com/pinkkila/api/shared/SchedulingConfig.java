package com.pinkkila.api.shared;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on scheduled tasks for the whole api: {@code @Scheduled} methods such as the {@code FailedEventResubmissionJob},
 * and Spring Modulith's staleness monitor, which doesn't enable scheduling itself.
 * <p>
 * It's a separate class rather than an annotation on the application class, so test slices like
 * {@code @WebMvcTest} don't start the scheduler.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {
}
