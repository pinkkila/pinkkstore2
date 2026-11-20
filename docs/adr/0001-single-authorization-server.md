# 0001 – One authorization server for customers and employees

- **Status:** Accepted
- **Date:** 2026-11-20

## Context

Pinkkstore has two kinds of users:

- **Customers** use the store. Anyone can sign up.
- **Employees** will use the CRM, which comes after the store. They can do much more: manage products, see every
  order and adjust customers' coin balances.

In real companies these identities are usually kept apart. Customer identity (CIAM) is often a dedicated service or
product, while employees sign in through the company's workforce identity provider, such as Entra ID or Okta. That
raises the question of whether Pinkkstore should run two authorization servers.

Two Spring Authorization Server applications would be almost the same code twice. It would also model something
companies rarely build themselves: a second, homegrown identity provider for employees.

## Decision

- One authorization server (`auth-server`) serves both customers and employees.
- They are kept apart inside it:
  - **Separate clients.** `store-bff` now, `crm-bff` later, each with its own scopes (`store`, `crm`) and token
    lifetimes. Employee tokens will get a shorter refresh token lifetime, because they can do more.
  - **Roles in tokens.** Accounts have roles (`CUSTOMER`, `EMPLOYEE`, `ADMIN`), and the access token carries them in
    a `roles` claim. The api checks both the scope and the role.
  - **No self-service for employees.** Sign-up always creates a `CUSTOMER`. Employees are created by an admin or, in
    development, by the seed data.
  - **The CRM client will only accept employees.** When `crm-bff` is added, the authorization endpoint will reject
    users without the `EMPLOYEE` role for that client with `access_denied`.
- The api doesn't hard-code a single issuer, so it can trust a second one later.

## Consequences

- One codebase and one deployment to maintain, test and secure.
- Customers and employees share one login page and one login session. A browser signed in as a customer that opens
  the CRM is rejected, and has to sign out first.
- Employee-specific features, such as mandatory MFA, have to be added inside the same server. Spring Security 7's
  multi-factor authentication support makes that possible per client or role.
- **In production**, employees would more likely sign in through the company's workforce IdP. The path there:
  register that IdP as a second issuer, and make the api accept both issuers with Spring Security's
  `JwtIssuerAuthenticationManagerResolver`. This could also be demonstrated in this project by signing employees in
  through Keycloak or GitHub.
