# Problem types

Every error from the `api` is a Problem Details response (RFC 9457) with the content type
`application/problem+json`:

```json
{
  "type": "https://github.com/pinkkila/pinkkstore2/blob/main/docs/problem-types.md#insufficient-coins",
  "title": "Insufficient coins",
  "status": 422,
  "detail": "The wallet has 20 coins, but 80 are required.",
  "instance": "/store/orders",
  "balance": 20,
  "required": 80
}
```

- **`type`** identifies the problem. It's a link to the type's section on this page. Clients should compare it with
  the URIs listed here, never with `title` or `detail`.
- **`title`** is the same for every occurrence of a type.
- **`detail`** explains this occurrence, in English, for a developer or a log. Don't show it to customers unchanged.
- **`instance`** is the path of the request that failed.
- Other members, such as `balance`, are defined by the type.

When there's no `type`, RFC 9457 reads it as `about:blank`: the status code says everything, and `title` is the
status's reason phrase. The api uses that for 401, 403, 404, 405, 500 and the other statuses without a type below.
A 500 never includes the exception's message. See [ADR 0011](adr/0011-problem-details.md) for why the types are
designed this way.

| Type                                                | Status | Extension members      |
|-----------------------------------------------------|--------|------------------------|
| [`invalid-request`](#invalid-request)               | 400    | `errors`               |
| [`concurrent-modification`](#concurrent-modification) | 409  |                        |
| [`insufficient-coins`](#insufficient-coins)         | 422    | `balance`, `required`  |
| [`idempotency-key-reused`](#idempotency-key-reused) | 422    |                        |

## invalid-request

**400 Bad Request.** The request itself is wrong: a body that isn't valid JSON or breaks a rule, or a parameter that's
missing, has the wrong type or breaks a rule. For example, a product id that isn't a UUID.

- **`errors`**: always present. One `{ "field": "...", "message": "..." }` for each invalid value, or an empty list
  when no field is to blame, e.g. for a body that isn't valid JSON. A value of the wrong type gets the message
  `Invalid value`, and the value itself is never echoed.

**What to do:** fix the request. Sending it again unchanged fails the same way.

## concurrent-modification

**409 Conflict.** Another request changed the same data at the same time. The api retries such conflicts itself,
and this is returned only when the retries ran out.

**What to do:** send the request again. If it carries an idempotency key, it can't be applied twice.

## insufficient-coins

**422 Unprocessable Content.** The customer's wallet doesn't have enough coins. Nothing was charged.

- **`balance`**: the coins in the wallet.
- **`required`**: the coins the request needed.

**What to do:** show the customer how many coins they have. Sending the request again fails the same way until the
balance changes.

## idempotency-key-reused

**422 Unprocessable Content.** The idempotency key was already used for a request with another amount, type or
reference. The first request's result stands, and nothing was changed. This follows the IETF Idempotency-Key header
draft, which recommends 422 for a key reused with a different payload.

**What to do:** use a new key for a new operation. Repeating the original request with its key is safe, and returns
the original result.
