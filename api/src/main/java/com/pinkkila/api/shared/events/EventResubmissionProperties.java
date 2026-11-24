package com.pinkkila.api.shared.events;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of {@link FailedEventResubmissionJob}, under {@code app.event-resubmission}.
 *
 * @param cron        when the job runs, as a Spring cron expression ({@code -} turns it off). The {@code @Scheduled}
 *                    annotation reads it through a placeholder.
 * @param maxAttempts how many times a listener is called for one publication, the first call included, before the
 *                    job gives up on it
 */
@ConfigurationProperties("app.event-resubmission")
record EventResubmissionProperties(String cron, int maxAttempts) {

    EventResubmissionProperties {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("app.event-resubmission.max-attempts must be at least 1");
        }
    }

}
