# 0004 – No personal data in the ID token

- **Status:** Accepted
- **Date:** 2026-11-20

## Context

The BFF signs users in with OpenID Connect and receives an ID token. When the user signs out, the BFF has to send
that ID token back to the auth server as the logout request's `id_token_hint`. RP-Initiated Logout 1.0 only makes
the hint RECOMMENDED, but Spring Authorization Server 7.1 rejects a logout request without it (`invalid_request`).

The logout request is a browser navigation. In the planned design, the BFF answers `POST /logout` with `202` and
the auth server's logout URL in `Location`, and store-web's JavaScript navigates there:

```
http://localhost:9000/connect/logout?id_token_hint=<the ID token>&post_logout_redirect_uri=...
```

An ID token is a signed JWT, not an encrypted one. Anyone who has it can decode its claims. So everything in the ID
token ends up:

- in store-web's JavaScript, which any XSS bug could read
- in the address bar and the browser history
- in the access logs of anything in front of the auth server that records full URLs, such as a load balancer or a
  CDN

Phase 1 first added an `email` claim to the ID token when the `email` scope was granted. Every logout would then have
put the user's email in all of those places, and broken the rule that emails never appear in logs.

OpenID Connect doesn't require the email in the ID token. OpenID Connect Core 1.0, section 5.4:

> The Claims requested by the profile, email, address, and phone scope values are returned from the UserInfo
> Endpoint, as described in Section 5.3.2, when a response_type value is used that results in an Access Token being
> issued. However, when no Access Token is issued (which is the case for the response_type value id_token), the
> resulting Claims are returned in the ID Token.

Pinkkstore uses the authorization code flow, which issues an access token. Putting the email in the ID token was our
choice, not something the spec asked for.

The BFF doesn't need the email either. store-web gets the signed-in customer, including the email, from the api's
`/store/me`. The api reads the email from the access token, which stays in the BFF and is only sent to the api.

## Decision

- **The ID token carries only identifiers and timestamps:** Spring's defaults `iss`, `sub`, `aud`, `azp`,
  `auth_time`, `exp`, `iat`, `jti`, `nonce` and `sid`. The token customizer only adds claims to the access token.
- **`store-bff` isn't registered for the `email` scope.** Its scopes are `openid` and `store`, and an authorization
  request for `email` is rejected with `invalid_scope`. Without `email` or `profile`, Spring's OAuth client doesn't
  call the UserInfo endpoint either.
- **The access token keeps the `email` claim**, because the api uses it to create and update the customer profile.
- **Tests guard both:** the ID token's claims must be a subset of the list above, and a request for the `email`
  scope must fail.

## Alternatives considered

- **Send the logout request as a POST form instead of a GET.** The spec says the auth server must support both. A
  POST keeps the token out of the browser history and access logs. But the token would still reach the browser, in
  the auto-submitting form, and the BFF would need a custom logout handler. That's extra work for no gain once the ID
  token holds nothing personal.
- **Send `client_id` instead of `id_token_hint`.** The spec allows it, but Spring Authorization Server requires the
  hint. Without it, the spec also says the auth server must ask the user to confirm the logout, so every sign-out
  would show an extra page.
- **Encrypt the ID token.** OpenID Connect allows encrypted ID tokens, but Spring Security's JWT encoder only signs.
  It would be a lot of custom code to protect data the BFF doesn't need.
- **Keep the email and accept the exposure.** It's the user's own email in their own browser, so the risk is small.
  The logs are the real problem, and there's no benefit to set against it.

## Consequences

- A logout URL reveals only the user's UUID, which means nothing outside Pinkkstore, plus the `sid` and timestamps.
  The `sid` is a hash of the auth server's session id, not the session cookie, so it can't be used to take over the
  session.
- If the BFF ever needs the email itself, it should get it from the UserInfo endpoint with the `email` scope, not from
  the ID token. Spring's default UserInfo mapper copies its claims from the ID token, so that also needs a custom
  mapper that reads the email from the account.
- The same rule applies to `crm-bff` when it's added.

## References

- [OpenID Connect Core 1.0, section 5.4: Requesting Claims using Scope Values](https://openid.net/specs/openid-connect-core-1_0.html#ScopeClaims)
- [OpenID Connect RP-Initiated Logout 1.0, section 2](https://openid.net/specs/openid-connect-rpinitiated-1_0.html#RPLogout)
- [Stack Overflow: Does OIDC require the email claims to be included in the ID token?](https://stackoverflow.com/questions/78696443/does-oidc-require-the-email-claims-to-be-included-in-the-id-token)
