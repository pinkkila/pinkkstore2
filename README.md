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
| [`auth-server`](auth-server)   | 9000 | Spring Authorization Server: sign-up, login, logout, issues JWTs.              | Implemented |
| [`api`](api)                   | 8090 | Business logic as a Spring Modulith application: catalog, customers, coin wallet. | Scaffolded |
| [`store-bff`](store-bff)       | 8080 | Confidential OAuth client and gateway for the storefront. Tokens stay server-side. | Scaffolded |
| [`store-web`](store-web)       | 3000 | Next.js storefront.                                                            | Scaffolded  |

Each service that stores data has its own database ([ADR 0003](docs/adr/0003-database-per-service.md)).

## Authorization server

`auth-server` is a Spring Authorization Server for the whole platform. Customers sign up and sign in on its own
pages, which are styled like the store. The BFF signs users in with the authorization code flow and PKCE. There is
no consent screen, because the BFF is a first-party client.

- **Users** are stored in PostgreSQL with bcrypt password hashes and roles (`CUSTOMER`, `EMPLOYEE`, `ADMIN`).
  Sign-up always creates a `CUSTOMER`. Users sign in with their email, and letter case doesn't matter.
- **The token subject is the user's UUID**, never the email, so changing an email doesn't change the user's identity
  in other services ([ADR 0002](docs/adr/0002-user-id-as-subject.md)).
- **Restarts don't sign anyone out.** OAuth authorizations (including refresh tokens) are stored in the database, and
  tokens are signed with a key loaded from configuration instead of one generated at startup.
- **Signing keys can be rotated without signing anyone out.** The auth server publishes several keys and signs with
  one, so tokens signed with the previous key keep verifying ([ADR 0005](docs/adr/0005-signing-key-rotation.md)).
- **Expired authorizations are deleted.** Spring never deletes stored authorizations, so an hourly job removes each
  one a day after its last token expired. The table doesn't grow forever, and old tokens and emails don't stay in
  the database. Tokens are looked up through hash indexes.
- **Logins are logged** with the user id and IP address. Failed logins are logged with the reason. Emails and
  passwords never appear in the logs.

**Tokens**

| Claim   | Access token                    | ID token                            |
|---------|---------------------------------|-------------------------------------|
| `sub`   | User UUID                       | User UUID                           |
| `aud`   | `pinkkstore-api`                | `store-bff`                         |
| `scope` | `openid store`                  | –                                   |
| `roles` | e.g. `["CUSTOMER"]`             | –                                   |
| `email` | The user's email                | –                                   |

Roles and the enabled status are read from the database every time a token is issued, so a disabled account can't
refresh its tokens.

The ID token carries only identifiers and timestamps. The BFF has to send it back through the browser when the user
signs out (as the `id_token_hint`), so personal data stays out of it. The access token never leaves the server side,
and the store gets the email from the api ([ADR 0004](docs/adr/0004-no-personal-data-in-id-token.md)).

| What                                | Lifetime                                   |
|-------------------------------------|--------------------------------------------|
| Authorization server login session  | 12 hours since the browser last visited it |
| Access token                        | 5 minutes                                  |
| Refresh token                       | 24 hours from login (not rotated)          |

**Production configuration.** Run with `SPRING_PROFILES_ACTIVE=prod` and these environment variables. If one is
missing, the server refuses to start and names the missing value.

| Variable                                                              | Value                                              |
|-----------------------------------------------------------------------|----------------------------------------------------|
| `AUTH_ISSUER`                                                         | Public URL of the auth server                      |
| `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD`                 | The `auth` database                                |
| `STORE_BFF_CLIENT_SECRET`                                             | Bcrypt hash of the BFF's client secret (`{bcrypt}...`) |
| `STORE_BFF_URL`, `STORE_WEB_URL`                                      | Public URLs of the BFF and the store               |
| `APP_SIGNINGKEYS_ACTIVEKEYID`                                         | Id (`kid`) of the key that signs, e.g. `2026-11`   |
| `APP_SIGNINGKEYS_KEYS_<n>_KEYID`, `APP_SIGNINGKEYS_KEYS_<n>_PRIVATEKEY`, `APP_SIGNINGKEYS_KEYS_<n>_PUBLICKEY` | One set per published key (`n` = 0, 1, …): its id and its PEM files, as locations (`file:/run/secrets/2026-11.pem`) or as `base64:` followed by the base64-encoded file. A retired key has no private key. |

**Rotating the signing key.** Each step below is a configuration change. Roll it out to every instance before
starting the next step ([ADR 0005](docs/adr/0005-signing-key-rotation.md)):

1. **Publish:** add the new key with both PEM files, and leave `active-key-id` unchanged. Locally, create it with
   `scripts/generate-dev-keys.sh dev-2`.
2. **Switch:** set `active-key-id` to the new key, and remove the old key's private key. Keep its public key.
3. **Retire:** at least 35 minutes later, remove the old key. That's the longest token lifetime (30 minutes) plus the
   time the api caches keys (5 minutes).

If a key may have leaked, do all three steps at once: add the new key as the active key and remove the leaked one.
Api calls with access tokens signed by the leaked key fail until the BFF refreshes them, at most 5 minutes later.
Nobody has to sign in again. Restart the api to stop it trusting the leaked key from its cache straight away. Never
reuse a key id for a different key, because the api caches keys by id.

## Running locally

**Prerequisites:** JDK 25, Docker, Node.js 20.9 or later, and pnpm.

Each Spring service has its own `compose.yaml`. When you start the service, Spring Boot's Docker Compose support
starts its PostgreSQL container and stops it again on shutdown:

| Service       | Database | Host port |
|---------------|----------|-----------|
| `auth-server` | `auth`   | 5432      |
| `api`         | `api`    | 5433      |

**Authorization server.** Generate the local signing keys once, then start the server with the `dev` profile:

```bash
cd auth-server
scripts/generate-dev-keys.sh                              # creates .local/keys/dev-1.pem (gitignored)
./gradlew bootRun --args='--spring.profiles.active=dev'
```

The `dev` profile creates two demo accounts, both with the password `password`:

| Email                      | Role       |
|----------------------------|------------|
| `customer@pinkkstore.dev`  | `CUSTOMER` |
| `employee@pinkkstore.dev`  | `EMPLOYEE` |

The sign-in page is at http://localhost:9000/login and the sign-up page at http://localhost:9000/register.

**The other services:**

```bash
cd api && ./gradlew bootRun
cd store-bff && ./gradlew bootRun
cd store-web && pnpm install && pnpm dev
```

<!-- TODO (Phases 2-4): start order and the URL to open once the store works end to end. -->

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

| ADR                                                     | Decision                                   |
|---------------------------------------------------------|--------------------------------------------|
| [0001](docs/adr/0001-single-authorization-server.md)    | One authorization server for customers and employees |
| [0002](docs/adr/0002-user-id-as-subject.md)             | The user's id is the token subject         |
| [0003](docs/adr/0003-database-per-service.md)           | Database per service                       |
| [0004](docs/adr/0004-no-personal-data-in-id-token.md)   | No personal data in the ID token           |
| [0005](docs/adr/0005-signing-key-rotation.md)           | Signing key rotation with a key ring in configuration |
| [0006](docs/adr/0006-modular-monolith.md)               | The api is a modular monolith              |
| [0007](docs/adr/0007-coin-wallet-as-ledger.md)          | The coin wallet is a ledger                |
| [0010](docs/adr/0010-just-in-time-customer-provisioning.md) | Customers are created just in time     |

## Known limitations

- **Work in progress:** the api, BFF and storefront are scaffolded, and their features are being implemented.
- **Sign-up reveals registered emails.** "An account with this email already exists" tells a visitor that the email
  has an account. Real systems avoid this by always answering "check your email" and sending a message instead.
- **No email verification, password reset, rate limiting or account lockout** yet.
- **The auth server's login session is in memory.** A restart doesn't invalidate tokens, but users have to enter their
  password again the next time they sign in.
- **Key rotation is manual.** It follows the runbook above. For the AWS deployment, ADR 0005 plans to keep the
  signing key in AWS KMS, so the private key never leaves KMS.
- **Refresh tokens aren't rotated,** because Spring's OAuth client doesn't serialize parallel refreshes. A refresh
  token is valid for 24 hours from login.
