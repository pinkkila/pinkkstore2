package com.pinkkila.api.shared.events;

import com.pinkkila.api.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The event publication registry against the table Flyway creates, so a schema that doesn't match what Spring
 * Modulith expects fails here, e.g. after a Modulith upgrade. Also covers {@link FailedEventResubmissionJob}.
 * <p>
 * Listeners run asynchronously after the commit, so the tests wait for their outcome.
 */
@IntegrationTest
// The tests run the job themselves, so the schedule doesn't resubmit anything in between
@TestPropertySource(properties = "app.event-resubmission.cron=-")
@Import(ProbeEventListener.class)
@DisplayName("Event publication registry")
class EventPublicationRegistryTests {

    // app.event-resubmission.max-attempts in application.yaml
    private static final int MAX_ATTEMPTS = 5;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ProbeEventListener listener;

    @Autowired
    private FailedEventResubmissionJob resubmissionJob;

    @Test
    @DisplayName("Should store the event in the same transaction that publishes it")
    void publish_StoresPublicationInSameTransaction() {
        UUID eventId = UUID.randomUUID();

        this.transaction.executeWithoutResult(status -> {
            this.events.publishEvent(new ProbeEvent(eventId));

            assertThat(publication(eventId)).isPresent();
        });
    }

    @Test
    @DisplayName("Should neither store nor deliver an event when its transaction rolls back")
    void rollback_StoresAndDeliversNothing() {
        UUID eventId = UUID.randomUUID();

        this.transaction.executeWithoutResult(status -> {
            this.events.publishEvent(new ProbeEvent(eventId));
            status.setRollbackOnly();
        });

        assertThat(publication(eventId)).isEmpty();
        await().during(Duration.ofMillis(500)).until(() -> !this.listener.hasHandled(eventId));
    }

    @Test
    @DisplayName("Should deliver the event after the commit and delete the publication once the listener completes")
    void listenerSucceeds_DeletesPublication() {
        UUID eventId = publish();

        await().until(() -> this.listener.hasHandled(eventId));
        await().until(() -> publication(eventId).isEmpty());
    }

    @Test
    @DisplayName("Should keep the publication as FAILED when the listener throws")
    void listenerFails_KeepsPublicationAsFailed() {
        UUID eventId = UUID.randomUUID();
        this.listener.failTimes(eventId, 1);

        publish(eventId);

        awaitFailed(eventId, 1);
    }

    @Test
    @DisplayName("Should resubmit a failed publication until the listener succeeds")
    void resubmission_RetriesUntilListenerSucceeds() {
        UUID eventId = UUID.randomUUID();
        this.listener.failTimes(eventId, 2);
        publish(eventId);
        awaitFailed(eventId, 1);

        this.resubmissionJob.resubmitFailedPublications();
        awaitFailed(eventId, 2);
        this.resubmissionJob.resubmitFailedPublications();

        await().until(() -> this.listener.hasHandled(eventId));
        await().until(() -> publication(eventId).isEmpty());
    }

    @Test
    @DisplayName("Should give up after the maximum number of attempts and keep the publication as FAILED")
    void resubmission_StopsAfterMaxAttempts() {
        UUID eventId = UUID.randomUUID();
        this.listener.failTimes(eventId, Integer.MAX_VALUE);
        publish(eventId);
        awaitFailed(eventId, 1);
        for (int attempts = 2; attempts <= MAX_ATTEMPTS; attempts++) {
            this.resubmissionJob.resubmitFailedPublications();
            awaitFailed(eventId, attempts);
        }

        this.resubmissionJob.resubmitFailedPublications();

        await().during(Duration.ofMillis(500))
                .until(() -> publication(eventId).equals(Optional.of(new Publication("FAILED", MAX_ATTEMPTS))));
        assertThat(this.listener.hasHandled(eventId)).isFalse();
    }

    private UUID publish() {
        UUID eventId = UUID.randomUUID();
        publish(eventId);
        return eventId;
    }

    private void publish(UUID eventId) {
        this.transaction.executeWithoutResult(status -> this.events.publishEvent(new ProbeEvent(eventId)));
    }

    private void awaitFailed(UUID eventId, int attempts) {
        await().until(() -> publication(eventId).equals(Optional.of(new Publication("FAILED", attempts))));
    }

    private Optional<Publication> publication(UUID eventId) {
        return this.jdbcClient.sql("""
                        SELECT status, completion_attempts FROM event_publication
                        WHERE event_type = ? AND serialized_event LIKE ?
                        """)
                .param(ProbeEvent.class.getName())
                .param("%" + eventId + "%")
                .query(Publication.class)
                .optional();
    }

    private record Publication(String status, Integer completionAttempts) {
    }

}
