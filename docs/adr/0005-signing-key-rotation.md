# 0005 – Signing key rotation with a key ring in configuration

- **Status:** Accepted
- **Date:** 2026-11-20

## Context

The auth server signs access tokens and ID tokens with an RSA key. The api verifies them with the public keys that
the auth server publishes at `/oauth2/jwks`. Phase 1 loaded exactly one key from configuration. Signing keys should
be replaced regularly, and at once if one may have leaked. With a single key, a replacement would break every token
that's in use at that moment: the api would have no key for tokens signed before the change.

OpenID Connect Core 1.0, section 10.1.1, describes the standard way to rotate:

> Keys can be rolled over by periodically adding new keys to the JWK Set at the jwks_uri location. The signer can
> begin using a new key at its discretion and signals the change to the verifier using the kid value. The verifier
> knows to go back to the jwks_uri location to re-retrieve the keys when it sees an unfamiliar kid value. The JWK Set
> document at the jwks_uri SHOULD retain recently decommissioned signing keys for a reasonable period of time to
> facilitate a smooth transition.

What Spring Security 7.1 does, checked against its code:

- **The default encoder refuses to sign when the key set holds more than one RSA key** ("Failed to select a key
  since there are multiple for the signing algorithm"). It offers `NimbusJwtEncoder#setJwkSelector` for choosing one,
  and the auth server uses a `JwtEncoder` bean when there is one.
- **The api's decoder caches the JWKS for 5 minutes** (the Nimbus default that Spring's resource server uses), and
  fetches it again when a token has an unknown `kid`.
- **Refresh tokens and authorization codes aren't signed.** They're random values stored in the database, so a
  rotation doesn't affect them.
- **Logout doesn't check the ID token's signature.** It finds the `id_token_hint` in the stored authorizations, so a
  retired key doesn't break logout.

## Decision

- **A key ring in configuration:** `app.signing-keys.keys` lists every published key, each with a key id and PEM
  files, and `app.signing-keys.active-key-id` names the key that signs.
  - The JWKS endpoint publishes the public part of every key.
  - A `JwtEncoder` bean signs only with the active key and puts its id in the token's `kid` header.
  - A key without a private key is published but can't sign. That's how a retired key is configured, and its
    private key is deleted from the secret store.
- **Startup fails with a clear message** when there are no keys, the active key is missing or has no private key,
  a key id is used twice, a file is missing, or a private and public key don't belong together.
- **Key ids are never reused.** The api caches keys by id, so a new key with an old id would never be fetched.
  Production ids are dates, such as `2026-11`.
- **A rotation takes three steps.** Each step is a configuration change rolled out to every instance before the next
  one starts:

  | Step       | Published | Signs with | Wait before the next step                                       |
  |------------|-----------|------------|-----------------------------------------------------------------|
  | 1. Publish | old + new | old        | until every instance publishes the new key                       |
  | 2. Switch  | old + new | new        | the longest token lifetime (30 min) + the api's JWKS cache (5 min) |
  | 3. Retire  | new       | new        | –                                                               |

  Step 1 matters even though the api fetches keys it doesn't know. During a rolling deploy, old and new instances run
  side by side. If a key were added and activated in one deploy, a new instance could sign with it while the api
  fetched the JWKS from an old instance that doesn't publish it yet.
- **If a key leaks, do all three steps in one change:** add the new key as active and remove the leaked one.
  - Requests with access tokens signed by the leaked key fail until the BFF refreshes them, at most 5 minutes later
    (the access token lifetime).
  - Refresh tokens aren't signed, so users don't have to sign in again.
  - The api may trust the leaked key for up to 5 more minutes, from its cache. Restarting the api drops it at once.

## Alternatives considered

- **Replace the key in one step.** Every token in use stops verifying, and during a rolling deploy the instances
  disagree about which key is valid.
- **Keys in the database, rotated automatically by the auth server**, as Keycloak and Duende IdentityServer do. A
  scheduled job would create, activate and retire keys by date. No one would have to remember to rotate. But the
  private keys would have to be stored encrypted (with a key-encryption key from KMS or the environment), instances
  must not create two keys at once, and tests need a controllable clock. That's a lot of code for a project with one
  deployment. The JWKS and encoder parts of this decision would stay the same if it's added later.
- **Set the `kid` in the token customizer** instead of the encoder's selector. That works too, but it splits key
  selection between two places. The selector keeps it next to the keys.

## Consequences

- Rotation is a manual runbook (README, "Rotating the signing key") until it's automated.
- The JWKS endpoint publishes one to three keys: a retired key, the active key and a new key that will become active.
- Tokens, refresh tokens and logout keep working through a rotation, and nobody is signed out.
- The api's 5-minute JWKS cache sets how long a removed key is still trusted.

## Production keys

### Before AWS: PEM files

A deployment without AWS mounts the PEM files read-only into the container and sets the key ring with environment
variables, as the README describes. A key can also be given as a `base64:` value, for example from a secret store
that only supports environment variables. Keys are rotated by hand with the runbook.

### On AWS: signing in KMS (planned for the AWS deployment phase)

On AWS, the active key will be an AWS KMS key, and the private key never leaves KMS. The auth server asks KMS to sign
each token, and gets the public keys for the JWKS from KMS.

- **It adds to the ring, it doesn't replace it.**
  - A key in the ring gets a `kms-key-id` (a KMS key ARN or alias) instead of a `private-key`.
  - A `KmsJwtEncoder` signs when the active key is a KMS key. It's needed because Spring's encoder can only sign
    with a private key it holds itself.
  - Local development and the tests keep their PEM keys.
  - The service's IAM role needs `kms:Sign` and `kms:GetPublicKey` on the signing keys.
- **Rotation keeps the three steps above**, starting with creating a new KMS key. KMS doesn't rotate asymmetric keys
  automatically. The ring then holds key ids and public keys, nothing secret, so it can be plain configuration.
- **The cost is small** (checked on 2026-11-20, eu-north-1):
  - A KMS key costs $1 a month, billed by the hour for as long as the key exists, whether the service runs or not.
  - Signing requests with RSA 2048 cost $0.03 per 10,000.
  - A key scheduled for deletion is free.

  A retired key's public key can be published from an exported copy. So the old KMS key can be scheduled for deletion
  as soon as it stops signing, and the project pays for about one key: roughly $1 a month.
- **KMS becomes a runtime dependency.** Every issued token needs a KMS call, so if KMS is slow or unavailable, logins
  and refreshes fail.
- **Why not now:** there's no AWS deployment yet. Until there is, only mocks or an emulator (LocalStack) would
  exercise the KMS code, while development and CI use PEM keys. Building it with the deployment means testing it
  against real KMS, together with the IAM role it needs. LocalStack can then cover it in CI.
- **Automation is optional.** A scheduled Lambda function could create the next KMS key and advance the ring. It
  would handle no secret material, so a bug in it couldn't leak a key. A yearly manual rotation with the runbook is
  also fine for a system this size.

### Considered: Secrets Manager with a rotation Lambda

AWS Secrets Manager can rotate a secret on a schedule by running a Lambda function you provide. The PEM key ring would
be one secret, and each run would advance the ring by one step:

1. It deletes the key retired in the previous run.
2. It activates the key published in the previous run, and retires the old active key.
3. It publishes a newly generated key.

The function would then force a rolling deployment, because ECS only reads secrets when a task starts. It needs no
auth server changes. But it automates the handling of private keys, where KMS removes them:

- **The secret holds every private key in the ring**, including the key waiting to become active, so one leak exposes
  them all. After a leak, the replacement has to be a brand-new key.
- **The private keys reach the containers as environment variables.** Anything that can read the process's
  environment can read them.
- **The secret change and the redeploy must both succeed.**
  - The ring tolerates two adjacent versions running side by side. So the function must not advance the ring again
    before the previous change is live on every instance.
  - An ECS rollback doesn't roll back the secret. So the function has to validate the new ring before making it
    current.
- **An emergency needs a separate path.** "Rotate immediately" runs the same steps, which would leave a leaked active
  key published as retired.
- **The function is privileged custom code.** It creates private keys, and AWS's ready-made rotation functions are for
  credentials such as database passwords.

## References

- [OpenID Connect Core 1.0, section 10.1.1: Rotation of Asymmetric Signing Keys](https://openid.net/specs/openid-connect-core-1_0.html#RotateSigKeys)
- [AWS KMS: Asymmetric keys](https://docs.aws.amazon.com/kms/latest/developerguide/symmetric-asymmetric.html)
- [AWS KMS pricing](https://aws.amazon.com/kms/pricing/)
- [AWS Secrets Manager: Rotate secrets](https://docs.aws.amazon.com/secretsmanager/latest/userguide/rotating-secrets.html)
