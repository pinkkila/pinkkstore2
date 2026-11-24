package com.pinkkila.api.shared.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Retries event listeners that failed.
 * <p>
 * Spring Modulith stores each event for an {@code @ApplicationModuleListener} in the {@code event_publication} table,
 * in the same transaction as the business change (a transactional outbox). If the listener throws, the publication
 * is marked {@code FAILED} and stays in the table. So are publications that got stuck because the app stopped
 * mid-way: Modulith's staleness monitor marks them {@code FAILED} ({@code spring.modulith.events.staleness.*}).
 * <p>
 * This job resubmits {@code FAILED} publications until the listener has been called
 * {@code app.event-resubmission.max-attempts} times. After that, the publication stays in the table as
 * {@code FAILED} and is logged at ERROR, once per instance: a listener that keeps failing has a bug that retrying
 * won't fix, and someone has to look at it.
 * <p>
 * Several instances can run the job at the same time. Modulith marks a publication {@code RESUBMITTED} with a
 * conditional update, so only one instance resubmits it. Listeners must still be idempotent, because an event can be
 * delivered twice, e.g. when the app stops after the listener's work but before the publication is completed.
 */
@Component
class FailedEventResubmissionJob {

    private static final Logger log = LoggerFactory.getLogger(FailedEventResubmissionJob.class);

    private final FailedEventPublications failedPublications;

    private final int maxAttempts;

    // The publications this instance has already reported as given up, so each is logged once and not every run
    private final Set<UUID> reportedAsGivenUp = ConcurrentHashMap.newKeySet();

    FailedEventResubmissionJob(FailedEventPublications failedPublications, EventResubmissionProperties properties) {
        this.failedPublications = failedPublications;
        this.maxAttempts = properties.maxAttempts();
    }

    @Scheduled(cron = "${app.event-resubmission.cron}")
    void resubmitFailedPublications() {
        this.failedPublications.resubmit(ResubmissionOptions.defaults().withFilter(this::shouldResubmit));
    }

    private boolean shouldResubmit(EventPublication publication) {
        String eventType = publication.getEvent().getClass().getSimpleName();
        if (publication.getCompletionAttempts() < this.maxAttempts) {
            log.info("Resubmitting failed event publication: id={}, event={}, attempts={}",
                    publication.getIdentifier(), eventType, publication.getCompletionAttempts());
            return true;
        }
        if (this.reportedAsGivenUp.add(publication.getIdentifier())) {
            log.error("Event publication failed {} times and won't be retried: id={}, event={}",
                    publication.getCompletionAttempts(), publication.getIdentifier(), eventType);
        }
        return false;
    }

}
