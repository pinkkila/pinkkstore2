package com.pinkkila.api.shared.events;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.modulith.events.ApplicationModuleListener;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A listener like the real ones: asynchronous, after commit, in its own transaction. Each test tells it how many
 * times to fail for its event before it succeeds.
 */
@TestComponent
class ProbeEventListener {

    private final Map<UUID, AtomicInteger> failuresLeft = new ConcurrentHashMap<>();

    private final Set<UUID> handled = ConcurrentHashMap.newKeySet();

    void failTimes(UUID eventId, int times) {
        this.failuresLeft.put(eventId, new AtomicInteger(times));
    }

    boolean hasHandled(UUID eventId) {
        return this.handled.contains(eventId);
    }

    @ApplicationModuleListener
    void on(ProbeEvent event) {
        AtomicInteger failures = this.failuresLeft.get(event.id());
        if (failures != null && failures.getAndDecrement() > 0) {
            throw new IllegalStateException("Failing on purpose for event " + event.id());
        }
        this.handled.add(event.id());
    }

}
