# 0003 – Database per service

- **Status:** Accepted
- **Date:** 2026-11-20

## Context

Pinkkstore has two services that store data:

- `auth-server` stores identity: user accounts, password hashes, roles and OAuth authorizations.
- `api` stores everything else: products, customer profiles, the coin ledger and, later, orders.

If both services used the same database, nothing would stop one service from reading or changing the other's
tables. Then they could no longer change their schemas or be deployed independently, and the boundary between
identity and business data would exist only by convention.

Local development should still be simple: starting a service should be enough to get its database.

## Decision

- Each service has **its own database and its own credentials**. No service reads or writes another service's tables.
- Each service owns its schema and changes it only through its own Flyway migrations.
- Services share data only through their APIs and tokens, never through the database. For example, the api learns
  about a new user from the `sub` claim of the access token, not by reading the `auth` database.
- **Locally**, each service has its own `compose.yaml` with its own Postgres container:

  | Service       | Compose file              | Database | User          | Host port |
  |---------------|---------------------------|----------|---------------|-----------|
  | `auth-server` | `auth-server/compose.yaml` | `auth`   | `auth_server` | 5432      |
  | `api`         | `api/compose.yaml`         | `api`    | `api`         | 5433      |

  Spring Boot's Docker Compose support starts the container on `bootRun` and connects the service to it. One shared
  container is not used, because Boot would connect every service to that container's single database.
- **Tests** use Testcontainers, so each test run gets its own throwaway Postgres.
- **In production**, the services get their database settings from environment variables. Whether that is one
  managed Postgres instance with a database per service, or a separate instance per service, is decided when
  deploying. Either way, each service has its own database and credentials.

## Consequences

- A change to one service's schema can't break the other service.
- Identity data (password hashes) stays in a database that the business service has no credentials for.
- No joins or transactions across services. A customer profile in the api is created the first time the api sees a
  new `sub`, instead of in the same transaction as the sign-up. That code has to be idempotent.
- Locally, two Postgres containers run instead of one. They are small, and each starts and stops with its service.
- Each service needs its own Flyway setup, Testcontainers configuration and database settings. This is a small amount
  of duplication across services.
