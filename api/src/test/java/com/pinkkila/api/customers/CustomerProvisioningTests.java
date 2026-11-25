package com.pinkkila.api.customers;

import com.pinkkila.api.TestcontainersConfiguration;
import com.pinkkila.api.shared.security.UserId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.PublishedEvents;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * {@link CustomerService#getOrCreate} with only the customers module and {@code shared} started (ADR 0006).
 * {@link PublishedEvents} collects every event published during a test, from any thread.
 * <p>
 * Not {@code @Transactional}: the parallel test needs real commits, and each call commits like a real request.
 */
@ApplicationModuleTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Customer provisioning")
class CustomerProvisioningTests {

    private static final String EMAIL = "alice@example.com";

    @Autowired
    private CustomerService customerService;

    @Autowired
    private CustomerRepository customers;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    @Test
    @DisplayName("Should create the customer on the first call and publish CustomerRegistered once")
    void firstCall_CreatesCustomerAndPublishesEvent(PublishedEvents events) {
        UserId subject = randomUserId();

        CustomerId id = customerService.getOrCreate(subject, EMAIL);

        Customer customer = customers.findById(id).orElseThrow();
        assertThat(customer.getSubject()).isEqualTo(subject);
        assertThat(customer.getEmail()).isEqualTo(EMAIL);
        assertThat(events.ofType(CustomerRegistered.class)).containsExactly(new CustomerRegistered(id));
    }

    @Test
    @DisplayName("Should return the same customer on later calls, without creating or publishing anything")
    void laterCalls_ReturnSameCustomer(PublishedEvents events) {
        UserId subject = randomUserId();

        CustomerId first = customerService.getOrCreate(subject, EMAIL);
        CustomerId second = customerService.getOrCreate(subject, EMAIL);

        assertThat(second).isEqualTo(first);
        assertThat(countCustomers(subject)).isEqualTo(1);
        assertThat(events.ofType(CustomerRegistered.class)).containsExactly(new CustomerRegistered(first));
    }

    @Test
    @DisplayName("Should update the stored email when the token's email has changed")
    void changedEmail_IsUpdated(PublishedEvents events) {
        UserId subject = randomUserId();
        CustomerId id = customerService.getOrCreate(subject, "old@example.com");

        CustomerId again = customerService.getOrCreate(subject, "new@example.com");

        assertThat(again).isEqualTo(id);
        assertThat(customers.findById(id).orElseThrow().getEmail()).isEqualTo("new@example.com");
        assertThat(events.ofType(CustomerRegistered.class)).hasSize(1);
    }

    @Test
    @DisplayName("Should create one customer and publish one event when two first calls run in parallel")
    void parallelFirstCalls_CreateOneCustomer(PublishedEvents events) throws Exception {
        UserId subject = randomUserId();
        CountDownLatch firstInserted = new CountDownLatch(1);
        CountDownLatch commitFirst = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // The first request inserts, then keeps its transaction open: getOrCreate joins this outer transaction
            Future<CustomerId> first = executor.submit(() -> transaction.execute(status -> {
                CustomerId id = customerService.getOrCreate(subject, EMAIL);
                firstInserted.countDown();
                awaitLatch(commitFirst);
                return id;
            }));
            assertThat(firstInserted.await(10, SECONDS)).isTrue();

            // The second request can't see the uncommitted row, so it tries to insert too. Postgres makes that
            // insert wait for the first transaction, which is what happens when two first requests really race.
            Future<CustomerId> second = executor.submit(() -> customerService.getOrCreate(subject, EMAIL));
            await().atMost(Duration.ofSeconds(10)).until(this::aSessionIsWaitingForALock);
            commitFirst.countDown();

            assertThat(second.get(10, SECONDS)).isEqualTo(first.get(10, SECONDS));
        } finally {
            commitFirst.countDown();
            executor.shutdownNow();
        }
        assertThat(countCustomers(subject)).isEqualTo(1);
        assertThat(events.ofType(CustomerRegistered.class)).hasSize(1);
    }

    private boolean aSessionIsWaitingForALock() {
        return jdbc.sql("""
                        SELECT count(*) FROM pg_stat_activity
                        WHERE datname = current_database() AND wait_event_type = 'Lock'
                        """)
                .query(Long.class)
                .single() > 0;
    }

    private long countCustomers(UserId subject) {
        return jdbc.sql("SELECT count(*) FROM customer WHERE subject = ?")
                .param(subject.value())
                .query(Long.class)
                .single();
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, SECONDS)) {
                throw new IllegalStateException("Timed out waiting for the test");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static UserId randomUserId() {
        return new UserId(UUID.randomUUID());
    }

}
