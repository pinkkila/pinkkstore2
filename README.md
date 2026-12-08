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
| [`api`](api)                   | 8090 | Business logic as a Spring Modulith application: catalog, customers, coin wallet. | Implemented |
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

## Api

`api` is the single backend for the store, and later for the CRM. It's one Spring Boot application divided into modules
with Spring Modulith ([ADR 0006](docs/adr/0006-modular-monolith.md)), and an OAuth2 resource server that accepts the
auth server's access tokens.

<!-- api modules: generated by ModularityTests, don't edit by hand -->
```mermaid
flowchart LR
    catalog
    customers
    shared
    wallet
    catalog --> shared
    customers --> shared
    wallet --> customers
    wallet -. "listens to CustomerRegistered" .-> customers
    wallet --> shared
```
<!-- end of api modules -->

A solid arrow means a module uses another module's API. A dotted one means it listens to another module's events.
`shared` holds what every module needs: security, Problem Details, the typed id converters and the event retry job.
`ModularityTests` checks in CI that modules use only each other's public API, that there are no cycles, and that this
diagram still matches the code.

- **`catalog`**: the products. The store reads them without signing in. The initial catalog is a database migration,
  so every environment has it.
- **`customers`**: the customer profile. It's created the first time a new user's access token reaches the api
  ([ADR 0010](docs/adr/0010-just-in-time-customer-provisioning.md)).
- **`wallet`**: the coins, as an append-only ledger with a cached balance
  ([ADR 0007](docs/adr/0007-coin-wallet-as-ledger.md)).

**From sign-up to 100 coins**
1. A user signs up on the auth server. Nothing calls the api.
2. The storefront's first request with the user's token creates the customer with `INSERT ... ON CONFLICT DO NOTHING`,
   so parallel first requests create one. In the same transaction, the api publishes `CustomerRegistered`, which
   Spring Modulith stores in an outbox table.
3. After the commit, the wallet module opens a wallet with a 100-coin `SIGNUP_BONUS` entry. If that fails, a job
   retries it every minute, up to 5 times.
4. The storefront asks for the coins at the same time as for the customer, so its wallet request often comes before
   the listener. Then that request opens the wallet itself. Whichever comes first opens it, and the other does nothing.

**Coins can't be spent twice.** Every change is a new ledger entry and a balance update in one transaction:
- the wallet's version stops two parallel debits from spending the same coins, and the losing one is retried in a
  new transaction;
- an idempotency key stops a repeated request from charging twice.

Tests run both races for real, with two transactions in parallel.

**Endpoints**

| Endpoint                                     | Access         | Returns                                                                   |
|----------------------------------------------|----------------|---------------------------------------------------------------------------|
| `GET /store/products?page=&size=`            | Public         | Active products by name, paged: `{ content, page }`, at most 100 per page |
| `GET /store/products/{id}`                   | Public         | An active product                                                         |
| `GET /store/me`                              | Customer token | `{ id, email }`. The first call creates the customer.                     |
| `GET /store/wallet`                          | Customer token | `{ balance, entries }`, with the latest 20 entries. Opens the wallet if needed. |
| `GET /store/wallet/entries?page=&size=`      | Customer token | The whole history, newest first, paged                                    |
| `GET /actuator/health`                       | Public         | `UP` when the api and its database are up                                 |
| `GET /.well-known/oauth-protected-resource`  | Public         | OAuth 2.0 Protected Resource Metadata (RFC 9728), from Spring Security    |

A customer token is an access token from the auth server with the `store` scope and the `CUSTOMER` role. Everything
else is denied, including `/crm/**` until the CRM exists.

### Errors

Every error from the api is an RFC 9457 Problem Details response (`application/problem+json`). When the status says
everything (401, 403, 404, 405, 500), there's no `type`, which RFC 9457 reads as `about:blank`. A 500 never includes
the exception's message. These errors have a type of their own. Each type URI links to its section in
[docs/problem-types.md](docs/problem-types.md) ([ADR 0011](docs/adr/0011-problem-details.md)):

| Type                                                                | Status | Meaning                                                          | Extension members     |
|---------------------------------------------------------------------|--------|------------------------------------------------------------------|-----------------------|
| [`invalid-request`](docs/problem-types.md#invalid-request)          | 400    | A malformed body, or a missing, mistyped or invalid parameter    | `errors`              |
| [`concurrent-modification`](docs/problem-types.md#concurrent-modification) | 409 | Another request changed the same data, and the retries ran out | |
| [`insufficient-coins`](docs/problem-types.md#insufficient-coins)    | 422    | The wallet doesn't have enough coins. Nothing was charged.       | `balance`, `required` |
| [`idempotency-key-reused`](docs/problem-types.md#idempotency-key-reused) | 422 | The idempotency key was used for a different operation          |                       |

### Calling the api by hand

Without the BFF, you get an access token the way the BFF would, with the authorization code flow and PKCE. Start
auth-server with the `dev` profile and the api, as described in "Running locally". Keep port 8080 free: the BFF
would catch the redirect.

1. Create the PKCE values, and open the sign-in URL in a private browser window:

   ```bash
   VERIFIER=$(openssl rand -base64 48 | tr '+/' '-_' | tr -d '=\n')
   CHALLENGE=$(printf '%s' "$VERIFIER" | openssl dgst -sha256 -binary | openssl base64 -A | tr '+/' '-_' | tr -d '=')
   echo "http://localhost:9000/oauth2/authorize?response_type=code&client_id=store-bff&scope=openid%20store&state=manual&redirect_uri=http://localhost:8080/login/oauth2/code/store-bff&code_challenge=$CHALLENGE&code_challenge_method=S256"
   ```

2. Sign in as `customer@pinkkstore.dev` with the password `password`, or create an account. The browser then fails to
   open `http://localhost:8080/login/oauth2/code/store-bff?code=...`, which is expected. Copy the `code` value.
3. Exchange the code for an access token in the same terminal. The code works once, within 5 minutes, and the access
   token lasts 5 minutes:

   ```bash
   CODE='paste-the-code-here'
   TOKEN=$(curl -s -u store-bff:store-bff-dev-secret \
     -d grant_type=authorization_code --data-urlencode "code=$CODE" \
     -d redirect_uri=http://localhost:8080/login/oauth2/code/store-bff -d code_verifier="$VERIFIER" \
     http://localhost:9000/oauth2/token | jq -r .access_token)
   ```

4. Call the api:

   ```bash
   curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8090/store/me | jq .
   curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8090/store/wallet | jq .
   ```

   The first call returns the customer's id and email. The second shows a balance of 100, with one `SIGNUP_BONUS`
   entry.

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
| [0011](docs/adr/0011-problem-details.md)                | Errors are RFC 9457 Problem Details        |

## Known limitations

- **Work in progress:** the BFF and the storefront are scaffolded, and their features are being implemented.
- **No purchases yet.** The wallet can debit and refund coins, but nothing calls that over HTTP until the shopping
  phase.
- **The problem type URIs assume the public repository `github.com/pinkkila/pinkkstore2`** on the branch `main`
  ([ADR 0011](docs/adr/0011-problem-details.md)).
- **Deleting an account in the auth server doesn't delete the api's customer or wallet.** That needs a deletion flow
  of its own ([ADR 0010](docs/adr/0010-just-in-time-customer-provisioning.md)).
- **Sign-up reveals registered emails.** "An account with this email already exists" tells a visitor that the email
  has an account. Real systems avoid this by always answering "check your email" and sending a message instead.
- **No email verification, password reset, rate limiting or account lockout** yet.
- **The auth server's login session is in memory.** A restart doesn't invalidate tokens, but users have to enter their
  password again the next time they sign in.
- **Key rotation is manual.** It follows the runbook above. For the AWS deployment, ADR 0005 plans to keep the
  signing key in AWS KMS, so the private key never leaves KMS.
- **Refresh tokens aren't rotated,** because Spring's OAuth client doesn't serialize parallel refreshes. A refresh
  token is valid for 24 hours from login.
