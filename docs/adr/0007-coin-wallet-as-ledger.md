# 0007 – The coin wallet is a ledger

- **Status:** Accepted
- **Date:** 2026-11-25

## Context

Customers pay with coins. Every new customer gets 100, purchases spend them, refunds give them back, and employees
will be able to correct a balance in the CRM.

The obvious design is a `balance` column that each purchase lowers. It has three problems:

- **No history.** Nobody can tell why a balance is what it is, so a support question or a bug can't be traced.
- **Lost updates.** Two purchases that run in parallel both read 100, both write their own result, and the coins
  are spent twice.
- **Double charges.** A retried request, or a double click, charges again.

## Decision

- **An append-only ledger with a cached balance.**
  - Every change is a `wallet_entry` row: a signed amount, a type (`SIGNUP_BONUS`, `PURCHASE`, `REFUND`,
    `ADJUSTMENT`), a reference such as an order id, and the time.
  - `wallet.balance` is the sum of the wallet's entries. It's updated in the same transaction as each new entry, so
    reading a balance never means adding up the history.
  - Entries are never updated or deleted. A refund is a new positive entry that references the original purchase.
  - The code enforces this. `WalletEntry.isNew()` is always `true`, so a save always inserts, and saving an entry
    again fails. The entry repository has no update or delete methods.
- **Whole coins only.** Amounts are `bigint`, never floating point. A check constraint keeps the balance at zero or
  above, as a safety net under the application's own check.
- **Optimistic locking against lost updates.**
  - `Wallet` has a `@Version`. Saving a wallet that another transaction has changed since it was loaded fails with
    `OptimisticLockingFailureException`.
  - Spring Framework 7's `@Retryable` then runs the whole debit again in a new transaction, at most 3 more times
    with short, jittered delays. The retry reads the new balance, so the second of two parallel purchases either
    succeeds with the coins that are left or fails with `InsufficientCoinsException`.
  - In Spring Framework 7.1, `@Retryable` and `@Transactional` work on the same method: the retry wraps the
    transaction, so each attempt gets a new one. A probe confirmed it with three attempts in three Postgres
    transactions.
- **Idempotency keys against double charges.**
  - Every debit and credit carries a key from the caller, e.g. derived from the order id. It's unique per wallet.
  - A repeated key with the same amount, type and reference returns the first call's entry and changes nothing.
  - A repeated key with different values is rejected (`IdempotencyKeyReusedException`). Returning the earlier
    result would hide a bug in the caller. Payment APIs reject this case the same way.
  - Two parallel requests with the same key: the second one fails the version check, and its retry finds the first
    one's entry. The unique constraint is a safety net behind that.
- **The wallet is opened by whoever gets there first.**
  - The wallet module listens to `CustomerRegistered` and opens a wallet with the 100-coin `SIGNUP_BONUS` entry
    (ADR 0006, ADR 0010).
  - The listener runs asynchronously after the customer is committed, and the storefront calls `/store/me` and
    `/store/wallet` at the same time right after sign-in. So the wallet request often arrives first. Every wallet
    operation therefore opens a missing wallet itself, with the same method.
  - `INSERT ... ON CONFLICT (customer_id) DO NOTHING` lets only one of them insert. The wallet and its bonus entry
    are inserted together, so a wallet never exists without its bonus.
- **The balance and the history are read in one snapshot.** `GET /store/wallet` reads them in a `REPEATABLE READ`
  transaction, so the balance always matches the entries shown.

## Alternatives considered

- **Pessimistic locking (`SELECT ... FOR UPDATE`).** No retries are needed, because the second transaction waits
  for the first. But every debit holds a row lock while it works, and the locking is hidden in a query. Optimistic
  locking fits better when conflicts are rare, as with one customer's own wallet.
- **One conditional update: `UPDATE wallet SET balance = balance - :amount WHERE id = :id AND balance >= :amount`.**
  This is the simplest correct version: atomic, with no version and no retry. But the balance rule then lives in
  SQL instead of the domain code, and the entry and the idempotency check still need the same transaction. It's a
  reasonable choice. The version-and-retry design was chosen because it keeps the rule in `Wallet`, and to
  demonstrate optimistic locking.
- **No cached balance, only `SUM(amount)`.** It can never be out of sync, but every read adds up the whole history,
  and there's no row to lock or version for concurrent debits.
- **Event sourcing.** The ledger already gives the history that matters. Rebuilding state from events would add a
  lot of machinery for one balance.

## Consequences

- Every balance can be explained from its entries, and tests check the invariant `SUM(amount) = balance` after
  every scenario.
- Two parallel debits can't overspend, and a repeated request can't charge twice. Both are tested deterministically:
  the first call holds its transaction open until Postgres shows the second one waiting for its lock.
- A debit must not join a caller's transaction. If it did, its retry would run in the caller's transaction, which the
  version conflict has already marked for rollback. The purchase flow (a later phase) has to call it outside one,
  or decide how the order and the debit commit together.
- If the wallet keeps changing through all the retries, the caller gets `OptimisticLockingFailureException`. Step 7
  maps it to `409 concurrent-modification`.
- The database doesn't stop an `UPDATE` or `DELETE` on `wallet_entry`: only the code does. A trigger, or a database
  role without those privileges, could enforce it there too if that's ever needed.
- A GET can open a wallet. That happens once per customer and is safe to repeat, like the customer provisioning in
  ADR 0010.
