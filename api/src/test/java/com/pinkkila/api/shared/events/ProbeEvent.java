package com.pinkkila.api.shared.events;

import java.util.UUID;

/**
 * A test-only event for {@link EventPublicationRegistryTests}. The id finds its row in {@code event_publication},
 * where the event is stored as JSON.
 */
record ProbeEvent(UUID id) {
}
