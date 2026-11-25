-- The wallet module's coin ledger (ADR 0007). Coins are whole numbers, never floating point.

-- One wallet per customer. The balance is a cached sum of the wallet's entries, updated in the same transaction as
-- each new entry. The version gives optimistic locking: two parallel debits can't both spend the same coins.
CREATE TABLE wallet
(
    id          uuid PRIMARY KEY DEFAULT uuidv7(),
    -- The customers module's CustomerId. No foreign key: a module never references another module's tables
    -- (ADR 0006). Unique, so a wallet is opened only once, whether by the sign-up event or by the customer's first
    -- wallet request.
    customer_id uuid   NOT NULL UNIQUE,
    -- A safety net: the application checks the balance before every debit
    balance     bigint NOT NULL CHECK (balance >= 0),
    version     bigint NOT NULL
);

-- The ledger. Entries are only ever inserted, never updated or deleted. A refund is a new positive entry that
-- references the original purchase.
CREATE TABLE wallet_entry
(
    id              uuid PRIMARY KEY     DEFAULT uuidv7(),
    wallet_id       uuid        NOT NULL REFERENCES wallet (id),
    -- Signed: positive adds coins, negative spends them
    amount          bigint      NOT NULL CHECK (amount <> 0),
    type            text        NOT NULL CHECK (type IN ('SIGNUP_BONUS', 'PURCHASE', 'REFUND', 'ADJUSTMENT')),
    -- What the entry is about, e.g. an order id. None for the sign-up bonus.
    reference       text,
    -- From the caller, e.g. derived from the order id, so a retried request doesn't charge twice
    idempotency_key text        NOT NULL,
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (wallet_id, idempotency_key)
);

-- The history, newest first
CREATE INDEX wallet_entry_history_idx ON wallet_entry (wallet_id, created_at DESC, id DESC);
