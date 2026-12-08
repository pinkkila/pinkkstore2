# 0011 – Errors are RFC 9457 Problem Details

- **Status:** Accepted
- **Date:** 2026-11-25

## Context

The api's clients are the BFF and the Next.js storefront, and later the CRM. They need to tell errors apart: show
"not enough coins" for one error, retry another, and fix the request for a third. RFC 9457 (Problem Details for HTTP
APIs) gives errors a standard JSON shape, and Spring Framework supports it. But several things are left to each API:

- Which errors get a problem type of their own, and which keep `about:blank`.
- What the type URIs look like. RFC 9457 says clients MUST use `type` as the problem's primary identifier.
  - It recommends absolute URIs, and that an `http(s)` type URI resolve to documentation.
  - It allows non-resolvable URIs such as `tag:`, but encourages resolvable ones.
- Where the mapping from exceptions to responses lives in a modular monolith. `GlobalExceptionHandler` is in
  `shared`, and every module depends on `shared`.
- What happens to an exception that nothing handles. Spring Boot's error page answers with its own
  `{ timestamp, status, error, path }` JSON, not Problem Details.

## Decision

- **`about:blank` when the status says everything**, as RFC 9457 defines it: 401, 403 (written by the security
  filter chain), 404, 405 and 500. The title is the status's reason phrase.
- **A type of its own only when a client must tell the error apart from others with the same status, or when the
  error carries extra members.** Four so far:
  - `invalid-request` (400): every 400 from Spring MVC for a request the client got wrong, with an `errors` list of
    `{ field, message }`;
  - `concurrent-modification` (409): optimistic locking failed, and any retries ran out;
  - `insufficient-coins` (422): with `balance` and `required`;
  - `idempotency-key-reused` (422): the status that the IETF Idempotency-Key header draft recommends.
- **Each title is fixed** (RFC 9457, section 3.1.3). `detail` explains the occurrence, but never echoes raw input or
  an exception's message.
- **Type URIs link to the documentation in the repository:**
  `https://github.com/pinkkila/pinkkstore2/blob/main/docs/problem-types.md#<slug>`.
  - Opening one shows the type's section, with its status, meaning, members and what a client should do.
  - They're absolute, and the same in every environment.
  - `ProblemType.BASE_URI` holds the prefix. It isn't configuration, because an identifier mustn't differ between
    environments.
- **Each module maps its own exceptions,** in its own `@RestControllerAdvice`, e.g. the wallet's
  `WalletProblemHandler`.
  - Domain exceptions don't know about HTTP, so other modules can call the wallet and handle its exceptions in Java.
  - `shared.web` offers the `ProblemType` record (slug, title, status), and maps what belongs to no module: Spring
    MVC's own exceptions, `NotFoundException` and `OptimisticLockingFailureException`.
- **Unhandled exceptions become 500 Problem Details at the error page.** `ProblemDetailsErrorController` replaces
  Boot's `BasicErrorController`.
  - The servlet container logs the exception with its stack trace, and forwards to `/error`.
  - The response has a generic detail and the failed request's path.
  - It also covers errors thrown outside Spring MVC.
- **No catch-all `@ExceptionHandler(Exception.class)`.**
  - It would also catch the `AuthenticationException`s that `@CurrentUser` and `@CurrentCustomer` throw on purpose,
    so Spring Security can answer 401, and turn them into 500s.
  - Whether it won over a module's handler would depend on the order of the advices.
- **Rejected requests are logged at WARN with the type and the status only.** Never the body, the email or any
  other personal data.

## Alternatives considered

- **A configurable base URI per environment** (the first plan). Clients compare `type` with a constant, so an
  identifier that changes between environments would break them.
- **`tag:` URIs.** They're stable and allowed, but they never resolve, and RFC 9457 encourages resolvable ones.
  room-reservation-api used `urn:room-reservation-api:`, which isn't a registered URN namespace.
- **A URI on Pinkkstore's own domain**, e.g. `https://<domain>/problems/insufficient-coins`. That's the usual choice
  for a product with a domain. Pinkkstore's isn't decided yet, and changing it later would change every identifier.
- **Exceptions that extend Spring's `ErrorResponseException`.** Spring would render them with no handler code. But
  the wallet's Java API would then carry HTTP status codes.
- **One global handler that maps every module's exceptions.** `shared` would depend on every module, which is a
  cycle, and `ApplicationModules.verify()` fails.
- **A type for every error, e.g. `product-not-found`.** A client can't do anything different with it than with a
  404, so it would only add identifiers to keep stable.

## Consequences

- A client branches on a handful of stable type URIs, and on the status for everything else.
- The type URIs depend on the repository staying at `github.com/pinkkila/pinkkstore2`, on the branch `main`. Moving
  either would be a breaking change for clients. The repository has no remote yet, so the URIs assume it will be
  published there, publicly.
- Adding a type means: a `ProblemType` constant in the module that owns the error, a section in
  `docs/problem-types.md` whose heading is the slug, a row in the README, and a test that asserts the type, status,
  title and content type.
- The unexpected-error path can't be tested with MockMvc, which doesn't forward to the error page. One test runs a
  real server for it.
- A request that the servlet container rejects before the application sees it, such as a malformed request line or
  oversized headers, still gets the container's own response. That can't come from the application.
