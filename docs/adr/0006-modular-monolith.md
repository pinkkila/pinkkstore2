# 0006 – The api is a modular monolith

- **Status:** Accepted
- **Date:** 2026-11-24

## Context

The api holds all of Pinkkstore's business logic: products, customer profiles and the coin wallet now, and the cart,
orders, inventory and the CRM's tools later.

There are two common shapes for that:

- **Microservices**, one service per business capability. They can be deployed and scaled independently, but every
  call between them goes over the network, and a purchase that touches the wallet, the order and the inventory
  becomes a distributed transaction. Each service also needs its own deploys, monitoring and API contracts, which is
  a lot of work for one developer and a small application.
- **One application.** Simple to run, but without enforced boundaries it tends to become a "big ball of mud": any
  class can call any other, and splitting it later gets harder every month.

There is also the question of how to split. The store and the CRM are different frontends, but they work on the
same data: the CRM manages the same products and adjusts the same wallets that the store shows. Splitting by
frontend would duplicate the domain.

## Decision

- `api` is **one Spring Boot application, divided into modules with Spring Modulith**. Each direct sub-package of
  `com.pinkkila.api` is a module, named after a business capability: `catalog`, `customers` and `wallet`, and later
  `orders` and `inventory`. `shared` holds what every module needs, such as security.
- The store and the CRM aren't modules. They are two sets of endpoints, `/store/**` and `/crm/**`, on the same
  modules, with different security rules.
- **A test checks the boundaries.** `ModularityTests` runs `ApplicationModules.verify()` in CI:
  - A module may use only another module's top-level public types, its API. Its sub-packages are internal, unless
    they are declared a `@NamedInterface`, like `shared.security`.
  - Dependency cycles between modules fail the build.
- **Modules talk in two ways:**
  - A direct call to another module's API, when the caller needs an answer now. For example, a purchase debits the
    wallet.
  - An event, when the caller only announces that something happened and doesn't care who reacts. For example,
    `CustomerRegistered` makes the wallet module open a wallet with the sign-up bonus.
- **Events go through a transactional outbox**, Spring Modulith's event publication registry:
  - An event is stored in the `event_publication` table in the same transaction as the change that caused it. If
    the transaction rolls back, there is no event. If it commits, the event isn't lost, even if the app stops right
    after.
  - Listeners (`@ApplicationModuleListener`) run after the commit, asynchronously, each in its own transaction. A
    failing listener doesn't undo the publisher's change.
  - A completed publication is deleted (`completion-mode: delete`), so the table holds only events in flight and
    failed ones.
  - `FailedEventResubmissionJob` resubmits failed publications every minute, until the listener has been called
    5 times. After that, the publication stays in the table and is logged at ERROR for someone to look at.
    Publications stuck because the app stopped mid-way are marked failed by Modulith's staleness monitor after
    5 minutes.
  - Republishing every incomplete event on restart is off. The Modulith documentation advises against it with
    several instances, because a restarting instance could republish events that another one is still processing.
  - Flyway creates the table, not Modulith, so Flyway stays the only tool that changes the schema.
- **One database for all modules** (ADR 0003 is about services, not modules). Each module reads and writes only its
  own tables and never joins another module's tables. `verify()` doesn't check SQL, so this rule is kept in review.
- **A module becomes its own service only for a concrete reason**, such as needing to scale or deploy on its own,
  another team owning it, or needing different technology. The events between modules are then the natural seams:
  Modulith can publish them to a message broker like Kafka without changing the publishers.

## Consequences

- One deployable and one database. Calls between modules are method calls that can share a database transaction,
  with no network failures or distributed transactions to handle.
- The boundaries are enforced by a test instead of a convention, and a violation fails CI.
- The module structure is documented from the code: `ModularityTests` also writes the module diagrams.
- Listeners must be idempotent, because an event can be delivered more than once: when it's resubmitted, or when the
  app stops after the listener's work but before the publication is completed. The wallet's sign-up bonus has an
  idempotency key for this reason.
- Events are eventually consistent. Right after a customer is created, the wallet may not exist yet for a moment,
  and the endpoints that need it have to handle that.
- Everything is deployed and scaled together, and one module's bug or load can affect the others. That's acceptable
  at this size.
- The outbox table's schema follows Spring Modulith's version. It has to be compared with the jar's schema when
  upgrading, and `EventPublicationRegistryTests` fails if they no longer match.
