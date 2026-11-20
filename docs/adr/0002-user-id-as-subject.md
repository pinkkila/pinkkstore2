# 0002 – The user's id is the token subject

- **Status:** Accepted
- **Date:** 2026-11-20

## Context

Every token the auth server issues has a `sub` (subject) claim that identifies the user. Other services use it as
the user's identity: the api stores customer profiles and coin wallets under it.

By default, Spring Authorization Server puts the authenticated principal's name into `sub`, and with form login that
name is whatever the user typed: here, an email address. Emails change. If `sub` were the email, changing it would
make the user a stranger to every other service, and their profile and coins would be lost. OpenID Connect also
requires `sub` to be stable and never reassigned to another user.

Users still sign in with their email, because that's what customers expect.

## Decision

- `sub` is the account's immutable UUID (a UUIDv7 generated when the account is created). It's never the email.
- Users sign in with their email. Emails are stored lower-cased, and the database has a unique index on
  `lower(email)` as a safety net.
- To get the UUID into `sub` without custom token code, `AccountUserDetailsService` looks the account up by email
  and returns a standard Spring Security `User` whose *username is the UUID*. `Authentication.getName()` is therefore
  the UUID everywhere: in `sub`, in the stored OAuth authorizations (`principal_name`) and in the logout check that
  compares the ID token's `sub` with the signed-in user.
- The email is sent as a separate `email` claim in the access token, so the api can show it and keep its copy up to
  date. The ID token doesn't carry it ([ADR 0004](0004-no-personal-data-in-id-token.md)).

## Consequences

- Changing an email doesn't affect tokens, stored authorizations or the api's data.
- No custom `sub` logic in the token customizer, and no custom principal class. A standard `User` serializes with
  Spring Security's built-in Jackson support when authorizations are stored in the database. A custom principal
  would need its own Jackson mixin.
- The "username" inside Spring Security is not what the user typed. Anything that displays
  `Authentication.getName()` shows a UUID, so the email has to be read from the account when it's needed.
- An unknown email and a wrong password give the same error, so the login form doesn't reveal which emails have
  accounts.
