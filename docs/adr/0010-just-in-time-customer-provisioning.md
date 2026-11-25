# 0010 – Customers are created just in time

- **Status:** Accepted
- **Date:** 2026-11-24

## Context

auth-server owns identity: email, password and roles. The api needs its own customer record for everything else.
The wallet, and later orders, belong to a customer, and the CRM will look customers up.

The two services have separate databases (ADR 0003), so nothing tells the api that someone has signed up. Something
has to create the api's customer, and there are several places to do it:

- **auth-server calls the api at sign-up.** Sign-up would then depend on the api being up. If the call fails after
  the account is saved, the two disagree, unless auth-server adds an outbox and retries. auth-server would also need
  credentials to call the api, and would have to know about customers, which aren't its concern.
- **auth-server publishes an event to a message broker.** That solves the failure case, but needs a broker
  (Kafka comes in a later phase), and the customer still appears only some time after sign-up.
- **The BFF calls a registration endpoint after login.** That puts business logic in the BFF, and every other client,
  such as a mobile app, would have to remember to do the same.
- **The api creates the customer the first time it sees the user's access token.** This is called just-in-time
  provisioning, and it's common with OpenID Connect and SAML identity providers.

## Decision

- **The api creates a customer the first time a valid customer token reaches it.** The token's `sub` is the user's
  id (ADR 0002), and its `email` claim gives the email.
- **Controllers declare `@CurrentCustomer CustomerId`.** Its argument resolver calls
  `CustomerService.getOrCreate(subject, email)`, so provisioning lives in one place, and any `/store/**` endpoint
  that needs the customer gets it. In practice it's usually the storefront's first `GET /store/me` after sign-in.
- **Parallel first requests create one customer.** `subject` is unique, and the insert is
  `INSERT ... ON CONFLICT (subject) DO NOTHING`, so only one request inserts. Postgres makes the other one wait until
  the first commits, then insert nothing and read the winner's row.
- **Only the request that inserted publishes `CustomerRegistered`,** in the same transaction (ADR 0006). The wallet
  module reacts by opening a wallet with the sign-up bonus.
- **The api has its own customer id.** Other modules store the `CustomerId`, not the auth-server's user id. If
  identity ever moves to another provider, only `subject` changes.
- **The email is a copy, kept up to date.** When the token's email is different from the stored one, the api
  updates it. The update only changes a different email, so parallel requests never conflict over it. The copy
  isn't unique: auth-server owns uniqueness.
- **Other modules get only the `CustomerId`.** The entity and the email stay in the customers module. Only
  `GET /store/me` returns the email.

## Consequences

- Sign-up doesn't depend on the api, and auth-server knows nothing about customers.
- Someone who signs up but never opens the store has no customer, and no wallet. The sign-up bonus is granted on the
  first visit, not at sign-up.
- Every request with `@CurrentCustomer` looks the customer up by subject, an indexed query. Only the first request
  writes.
- A GET request can create a row. That's safe to repeat: the result is the same customer however many times it
  runs.
- The email copy can lag behind. After an email change, a request with an older access token (they live 5 minutes)
  can write back the old email, until the next request with a new token. auth-server can't change emails yet.
- When auth-server deletes or disables an account, the api's customer stays. Deleting a customer's data (for example
  for GDPR) needs its own flow later, such as an event from auth-server.
- Employees never become customers: `/store/**` requires the `CUSTOMER` role.
