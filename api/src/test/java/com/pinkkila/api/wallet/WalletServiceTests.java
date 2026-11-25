package com.pinkkila.api.wallet;

import com.pinkkila.api.TestcontainersConfiguration;
import com.pinkkila.api.customers.CustomerId;
import com.pinkkila.api.customers.CustomerRegistered;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.PublishedEvents;
import org.springframework.modulith.test.Scenario;
import org.springframework.resilience.retry.MethodRetryEvent;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import static com.pinkkila.api.wallet.WalletEntryType.ADJUSTMENT;
import static com.pinkkila.api.wallet.WalletEntryType.PURCHASE;
import static com.pinkkila.api.wallet.WalletEntryType.REFUND;
import static com.pinkkila.api.wallet.WalletEntryType.SIGNUP_BONUS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * {@link WalletService} with the wallet module, the customers module and {@code shared} started (ADR 0006). The
 * customers module is included for its {@code CustomerId} converters: the wallet stores a {@code customer_id}.
 * <p>
 * Not {@code @Transactional}: the concurrency tests need real commits, and each call commits like a real request.
 * Every test ends by checking that the entries add up to the balance.
 */
@ApplicationModuleTest(extraIncludes = "customers")
@Import(TestcontainersConfiguration.class)
@DisplayName("Wallet")
class WalletServiceTests {

    @Autowired
    private WalletService walletService;

    @Autowired
    private WalletRepository wallets;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    @Nested
    @DisplayName("Opening")
    class Opening {

        @Test
        @DisplayName("Should open a wallet with 100 coins when a customer registers")
        void customerRegistered_OpensWalletWithBonus(Scenario scenario) {
            CustomerId customerId = CustomerId.generate();

            // The listener runs asynchronously after the publishing transaction commits
            scenario.publish(new CustomerRegistered(customerId))
                    .andWaitForStateChange(() -> wallets.findByCustomerId(customerId))
                    .andVerify(wallet -> assertThat(wallet).hasValueSatisfying(
                            it -> assertThat(it.getBalance()).isEqualTo(WalletService.SIGNUP_BONUS)));

            assertThat(entryTypes(customerId)).containsExactly(SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should open a wallet only once, however often it's opened")
        void openTwice_OpensOnce() {
            CustomerId customerId = CustomerId.generate();

            WalletId first = walletService.openWallet(customerId);
            WalletId second = walletService.openWallet(customerId);

            assertThat(second).isEqualTo(first);
            assertThat(entryTypes(customerId)).containsExactly(SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should open one wallet when the listener and the first request open it at the same time")
        void parallelOpens_OpenOneWallet() throws Exception {
            CustomerId customerId = CustomerId.generate();

            List<Outcome<WalletId>> outcomes = race(
                    () -> walletService.openWallet(customerId),
                    () -> walletService.openWallet(customerId));

            assertThat(outcomes.get(1).value()).isEqualTo(outcomes.get(0).value());
            assertThat(jdbc.sql("SELECT count(*) FROM wallet WHERE customer_id = ?")
                    .param(customerId.value()).query(Long.class).single()).isEqualTo(1);
            assertThat(entryTypes(customerId)).containsExactly(SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

    }

    @Nested
    @DisplayName("Debit and credit")
    class DebitAndCredit {

        @Test
        @DisplayName("Should debit 30 from 100, leaving 70 and an entry of -30")
        void debit30_Leaves70() {
            CustomerId customerId = customerWithWallet();

            WalletEntryResponse entry = walletService.debit(customerId, 30, PURCHASE, "order-1", "order-1");

            assertThat(entry.amount()).isEqualTo(-30);
            assertThat(entry.type()).isEqualTo(PURCHASE);
            assertThat(entry.reference()).isEqualTo("order-1");
            assertThat(balance(customerId)).isEqualTo(70);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should reject a debit of more coins than the balance and change nothing")
        void debit200_ThrowsAndChangesNothing() {
            CustomerId customerId = customerWithWallet();

            assertThatThrownBy(() -> walletService.debit(customerId, 200, PURCHASE, "order-1", "order-1"))
                    .isInstanceOfSatisfying(InsufficientCoinsException.class, e -> {
                        assertThat(e.getBalance()).isEqualTo(100);
                        assertThat(e.getRequired()).isEqualTo(200);
                    });

            assertThat(balance(customerId)).isEqualTo(100);
            assertThat(entryTypes(customerId)).containsExactly(SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should charge once for the same idempotency key and return the same entry")
        void sameIdempotencyKey_ChargesOnce() {
            CustomerId customerId = customerWithWallet();

            WalletEntryResponse first = walletService.debit(customerId, 30, PURCHASE, "order-1", "order-1");
            WalletEntryResponse repeated = walletService.debit(customerId, 30, PURCHASE, "order-1", "order-1");

            assertThat(repeated).isEqualTo(first);
            assertThat(balance(customerId)).isEqualTo(70);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should reject an idempotency key reused for a different amount and change nothing")
        void reusedIdempotencyKey_DifferentAmount_Throws() {
            CustomerId customerId = customerWithWallet();
            walletService.debit(customerId, 30, PURCHASE, "order-1", "order-1");

            assertThatThrownBy(() -> walletService.debit(customerId, 40, PURCHASE, "order-1", "order-1"))
                    .isInstanceOf(IdempotencyKeyReusedException.class);

            assertThat(balance(customerId)).isEqualTo(70);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should credit a refund as a new positive entry")
        void credit_Refund_AddsCoins() {
            CustomerId customerId = customerWithWallet();
            walletService.debit(customerId, 30, PURCHASE, "order-1", "order-1");

            WalletEntryResponse refund = walletService.credit(customerId, 30, REFUND, "order-1", "refund-order-1");

            assertThat(refund.amount()).isEqualTo(30);
            assertThat(balance(customerId)).isEqualTo(100);
            assertThat(entryTypes(customerId)).containsExactly(REFUND, PURCHASE, SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should reject entry types that don't fit the operation, and amounts that aren't positive")
        void invalidArguments_AreRejected() {
            CustomerId customerId = customerWithWallet();

            assertThatThrownBy(() -> walletService.debit(customerId, 10, REFUND, null, "a"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> walletService.credit(customerId, 10, PURCHASE, null, "b"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> walletService.credit(customerId, 10, SIGNUP_BONUS, null, "c"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> walletService.debit(customerId, 0, ADJUSTMENT, null, "d"))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThat(balance(customerId)).isEqualTo(100);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should open a missing wallet, with its bonus, before the first debit")
        void debit_WithoutWallet_OpensItFirst() {
            CustomerId customerId = CustomerId.generate();

            walletService.debit(customerId, 30, PURCHASE, "order-1", "order-1");

            assertThat(balance(customerId)).isEqualTo(70);
            assertThat(entryTypes(customerId)).containsExactly(PURCHASE, SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

    }

    @Nested
    @DisplayName("Concurrency")
    class Concurrency {

        @Test
        @DisplayName("Should let only one of two parallel debits of 80 spend the 100 coins")
        void parallelDebits_OnlyOneSucceeds(PublishedEvents events) throws Exception {
            CustomerId customerId = customerWithWallet();

            List<Outcome<WalletEntryResponse>> outcomes = race(
                    () -> walletService.debit(customerId, 80, PURCHASE, "order-1", "order-1"),
                    () -> walletService.debit(customerId, 80, PURCHASE, "order-2", "order-2"));

            assertThat(outcomes.get(0).value()).isNotNull();
            // The second one lost the version check, was retried, and then found only 20 coins
            assertThat(outcomes.get(1).failure()).isInstanceOf(InsufficientCoinsException.class);
            assertThat(retriesAfterVersionConflict(events)).hasSize(1);
            assertThat(balance(customerId)).isEqualTo(20);
            assertThat(entryTypes(customerId)).containsExactly(PURCHASE, SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

        @Test
        @DisplayName("Should charge once when two requests with the same idempotency key run in parallel")
        void parallelDebits_SameIdempotencyKey_ChargeOnce(PublishedEvents events) throws Exception {
            CustomerId customerId = customerWithWallet();

            List<Outcome<WalletEntryResponse>> outcomes = race(
                    () -> walletService.debit(customerId, 80, PURCHASE, "order-1", "order-1"),
                    () -> walletService.debit(customerId, 80, PURCHASE, "order-1", "order-1"));

            // The second one lost the version check, and its retry found the first one's entry
            assertThat(outcomes.get(1).value()).isEqualTo(outcomes.get(0).value());
            assertThat(retriesAfterVersionConflict(events)).hasSize(1);
            assertThat(balance(customerId)).isEqualTo(20);
            assertThat(entryTypes(customerId)).containsExactly(PURCHASE, SIGNUP_BONUS);
            assertLedgerAddsUp(customerId);
        }

        private Iterable<MethodRetryEvent> retriesAfterVersionConflict(PublishedEvents events) {
            return events.ofType(MethodRetryEvent.class)
                    .matching(event -> event.getFailure() instanceof OptimisticLockingFailureException);
        }

    }

    private record Outcome<T>(@Nullable T value, @Nullable Throwable failure) {
    }

    /**
     * Makes two calls collide the way two requests really do. The first call does its work and keeps its
     * transaction open, so its row locks stay held. The second call runs until Postgres makes it wait for one of
     * those locks. Then the first call commits, and the second one continues.
     */
    private <T> List<Outcome<T>> race(Supplier<T> first, Supplier<T> second) throws InterruptedException {
        CountDownLatch firstDone = new CountDownLatch(1);
        CountDownLatch commitFirst = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // The call joins this outer transaction, so its changes stay uncommitted until the latch opens
            Future<T> firstResult = executor.submit(() -> transaction.execute(status -> {
                T result = first.get();
                firstDone.countDown();
                awaitLatch(commitFirst);
                return result;
            }));
            assertThat(firstDone.await(10, SECONDS)).as("the first call has done its work").isTrue();

            Future<T> secondResult = executor.submit(second::get);
            await().atMost(Duration.ofSeconds(10)).until(this::aSessionIsWaitingForALock);
            commitFirst.countDown();

            return List.of(outcome(firstResult), outcome(secondResult));
        } finally {
            commitFirst.countDown();
            executor.shutdownNow();
        }
    }

    private static <T> Outcome<T> outcome(Future<T> future) throws InterruptedException {
        try {
            return new Outcome<>(future.get(10, SECONDS), null);
        } catch (ExecutionException e) {
            return new Outcome<>(null, e.getCause());
        } catch (TimeoutException e) {
            throw new AssertionError("The call didn't finish", e);
        }
    }

    private boolean aSessionIsWaitingForALock() {
        return jdbc.sql("""
                        SELECT count(*) FROM pg_stat_activity
                        WHERE datname = current_database() AND wait_event_type = 'Lock'
                        """)
                .query(Long.class)
                .single() > 0;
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

    private CustomerId customerWithWallet() {
        CustomerId customerId = CustomerId.generate();
        walletService.openWallet(customerId);
        return customerId;
    }

    private long balance(CustomerId customerId) {
        return wallets.findByCustomerId(customerId).orElseThrow().getBalance();
    }

    /**
     * The wallet's entry types, newest first.
     */
    private List<WalletEntryType> entryTypes(CustomerId customerId) {
        return jdbc.sql("""
                        SELECT e.type FROM wallet_entry e JOIN wallet w ON w.id = e.wallet_id
                        WHERE w.customer_id = ? ORDER BY e.created_at DESC, e.id DESC
                        """)
                .param(customerId.value())
                .query((rs, row) -> WalletEntryType.valueOf(rs.getString("type")))
                .list();
    }

    /**
     * The ledger's invariant: the cached balance is the sum of all the wallet's entries.
     */
    private void assertLedgerAddsUp(CustomerId customerId) {
        long sum = jdbc.sql("""
                        SELECT COALESCE(SUM(e.amount), 0) FROM wallet_entry e JOIN wallet w ON w.id = e.wallet_id
                        WHERE w.customer_id = ?
                        """)
                .param(customerId.value())
                .query(Long.class)
                .single();
        assertThat(sum).as("SUM(amount) of the entries").isEqualTo(balance(customerId));
    }

}
