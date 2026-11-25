-- The customers module's customer profiles. auth-server owns the identity (email, password, roles). The api creates
-- a customer the first time it sees a new token subject (ADR 0010).
CREATE TABLE customer
(
    -- The api's own id. Wallets and orders refer to it, so they never depend on the identity provider's id.
    id         uuid PRIMARY KEY     DEFAULT uuidv7(),
    -- The user's id in auth-server, the access token's sub (ADR 0002). Unique, so parallel first requests for the
    -- same user create one customer: INSERT ... ON CONFLICT (subject) DO NOTHING lets only one of them insert.
    subject    uuid        NOT NULL UNIQUE,
    -- A copy of the access token's email claim, updated when it changes. Not unique: auth-server owns uniqueness,
    -- and the copies can briefly repeat an address, e.g. when two users swap emails.
    email      text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    version    bigint      NOT NULL
);
