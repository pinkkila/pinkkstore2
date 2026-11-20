# Pinkkstore

An online store platform where customers shop with imaginary coins instead of real money. It's built from separate
services: an OAuth 2.0 / OpenID Connect authorization server, a backend-for-frontend (BFF) that keeps tokens out of
the browser, a modular-monolith API and a Next.js storefront. A CRM for employees will be added after the store.

> **Status:** work in progress. The services are being built one phase at a time. This README is filled in as each
> phase is finished.

**Tech stack**

| Area             | Technologies                                                                                              |
|------------------|-----------------------------------------------------------------------------------------------------------|
| Backend          | Java 25, Spring Boot 4.1, Spring Security, Spring Authorization Server, Spring Cloud Gateway Server MVC, Spring Modulith, Spring Data JDBC, Flyway |
| Frontend         | Next.js 16, React 19, TypeScript, Tailwind CSS, shadcn/ui, TanStack Query                                 |
| Data and tooling | PostgreSQL 18, Docker Compose, Gradle, pnpm                                                               |
| Testing          | JUnit 5, AssertJ, MockMvc, Testcontainers, Spring Modulith test support                                   |

## Architecture

```mermaid
flowchart LR
    Browser["Browser"]
    Web["store-web<br/>Next.js storefront"]
    BFF["store-bff<br/>OAuth client and gateway<br/>holds the tokens"]
    AS["auth-server<br/>sign-up, login, JWTs"]
    API["api<br/>modular monolith<br/>OAuth2 resource server"]
    AuthDB[("PostgreSQL<br/>auth")]
    ApiDB[("PostgreSQL<br/>api")]
    Browser -- " pages " --> Web
    Web -- " public product data " --> API
    Browser -- " session cookie " --> BFF
    Browser -. " login and logout redirects " .-> AS
    BFF -- " code exchange and token refresh " --> AS
    BFF -- " Bearer access token " --> API
    API -. " public signing keys (JWKS) " .-> AS
    AS --> AuthDB
    API --> ApiDB
```

| Service                        | Port | Responsibility                                                                 | Status      |
|--------------------------------|------|--------------------------------------------------------------------------------|-------------|
| [`auth-server`](auth-server)   | 9000 | Spring Authorization Server: sign-up, login, logout, issues JWTs.              | In progress |
| [`api`](api)                   | 8090 | Business logic as a Spring Modulith application: catalog, customers, coin wallet. | Scaffolded |
| [`store-bff`](store-bff)       | 8080 | Confidential OAuth client and gateway for the storefront. Tokens stay server-side. | Scaffolded |
| [`store-web`](store-web)       | 3000 | Next.js storefront.                                                            | Scaffolded  |

Each service that stores data has its own database ([ADR 0003](docs/adr/0003-database-per-service.md)).

## Running locally

**Prerequisites:** JDK 25, Docker, Node.js 20.9 or later, and pnpm.

Each Spring service has its own `compose.yaml`. When you start the service, Spring Boot's Docker Compose support
starts its PostgreSQL container and stops it again on shutdown:

| Service       | Database | Host port |
|---------------|----------|-----------|
| `auth-server` | `auth`   | 5432      |
| `api`         | `api`    | 5433      |

```bash
cd auth-server && ./gradlew bootRun
cd api && ./gradlew bootRun
cd store-bff && ./gradlew bootRun
cd store-web && pnpm install && pnpm dev
```

<!-- TODO (Phase 1-4): start order, the dev profile, demo users, dev signing keys, URL to open. -->

## Running the tests

```bash
cd <service> && ./gradlew test
```

The tests use Testcontainers, so Docker has to be running. They don't use the services' `compose.yaml` files.

For `store-web`:

```bash
cd store-web && pnpm lint && pnpm typecheck
```

## Architecture decisions

| ADR                                                     | Decision                     |
|---------------------------------------------------------|------------------------------|
| [0003](docs/adr/0003-database-per-service.md)           | Database per service         |

## Known limitations

- Work in progress: the services are scaffolded, and the features described above are being implemented.
