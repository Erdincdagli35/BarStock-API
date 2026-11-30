# BüfeStock security audit — development baseline

Review type: static source and dependency review of the backend `main` branch.
This is not a penetration test, dependency vulnerability scan, secret scan, or
production certification.

## Executive summary

**Release decision: NOT SAFE for public or production use.**

The current backend exposes inventory and reporting APIs without an authentication
or authorization layer. The schema has no business/tenant ownership columns. As a
result, the service must be treated as a single shared development dataset, not a
multi-tenant application.

## Findings

### SEC-001 — No authentication on API routes
- Severity: **Critical**
- Evidence: backend `pom.xml` has no Spring Security dependency; the API controllers
  do not declare authentication requirements; the documented API contract explicitly
  states authentication/authorization are out of scope.
- Impact: callers who can reach the service can read inventory and invoke state-changing
  category, product, receipt, transfer, recipe, sale and count endpoints.
- Required remediation: implement the agreed session-based authentication model
  (server-side session, secure cookie settings, idle and absolute expiry, password
  hashing with Argon2id, secure registration and login/logout flows).
- Verification required: anonymous requests are rejected; authenticated session succeeds;
  logout invalidates the session; idle and absolute expiry are enforced.

### SEC-002 — No business/tenant data isolation
- Severity: **Critical**
- Evidence: V2 schema has no business/account ownership key on categories, products,
  locations, stock batches, receipts, transfers, counts, recipes or sales; queries do
  not scope records to an authenticated business.
- Impact: the current data model cannot safely host multiple restaurants. Adding
  authentication alone would not prevent one business from accessing another's data.
- Required remediation: introduce the business/account model and enforce tenant scoping
  in every read/write query, preferably with database constraints and tests. Scope
  uniqueness (for example SKU and category name) to the business where appropriate.
- Verification required: two-business isolation tests for every resource family,
  including guessed IDs and nested references.

### SEC-003 — No role-based authorization
- Severity: **High**
- Evidence: no role model or endpoint-level authorization is present.
- Impact: once authentication is introduced, ordinary users could still perform
  administrative actions unless roles are enforced.
- Required remediation: define and enforce the agreed ADMIN / staff permission matrix
  for product setup, receipts, transfers, recipe changes, sales, counts and reporting.
- Verification required: least-privilege tests for each endpoint and HTTP method.

### SEC-004 — CSRF, CORS and browser security policy are not established
- Severity: **High**
- Evidence: no Spring Security configuration or explicit CSRF/CORS policy is present
  in the reviewed backend dependency/configuration baseline.
- Impact: the target browser session architecture has no demonstrated CSRF protection
  or origin allowlist. Security headers and cookie flags are also not evidenced.
- Required remediation: configure CSRF protection compatible with Angular, strict
  allowlisted origins, `HttpOnly`, `Secure`, and appropriate `SameSite` cookie
  settings, plus baseline security headers. Do not use wildcard origins with credentials.
- Verification required: cross-origin requests from an untrusted origin fail; unsafe
  requests without a valid CSRF token fail; session cookies have the intended flags.

### SEC-005 — Request validation and replay protection are incomplete
- Severity: **High**
- Evidence: request records do not use Bean Validation annotations; validation is
  hand-written and uneven across endpoints. Receipt creation has no demonstrated
  idempotency key or unique business-scoped invoice constraint.
- Impact: malformed or repeated requests may cause inconsistent business operations.
  Duplicate invoice submissions can create duplicate receipts and stock additions.
- Required remediation: add centralized DTO validation, explicit numeric bounds and
  business invariants, database uniqueness constraints, and idempotency for stock-changing
  operations.
- Verification required: boundary-value tests, duplicate/replay tests, and rollback tests.

### SEC-006 — Operational hardening is not evidenced
- Severity: **Medium**
- Evidence: this review did not establish automated secret scanning, dependency
  vulnerability scanning, rate limiting, audit logging, or production actuator exposure
  policy.
- Required remediation: add CI checks (dependency/SCA and secret scanning), request
  rate limits for authentication endpoints, security-relevant audit events, and a
  documented actuator exposure policy.
- Verification required: CI reports, configuration tests and operational log review.

## Positive controls observed

- SQL values are generally passed through JdbcTemplate parameters rather than string
  concatenation.
- Stock-changing controller methods use Spring transaction boundaries.
- The database schema contains checks for supported base units, positive conversion
  factors, non-negative batch balances and positive movement quantities.
- The Docker build runs Maven `clean verify` rather than skipping tests.

## Release gates

Do not expose this API to public users or onboard multiple businesses until SEC-001
and SEC-002 are implemented and verified. Do not call the application production-ready
until SEC-003 through SEC-006 have been addressed or explicitly risk-accepted.

## Scope limitations

- No live penetration test or external scan was run.
- No secret scan or dependency CVE scan was run.
- No authenticated test was possible because authentication is not implemented.
- No cross-tenant test was possible because the schema has no tenant ownership model.
- No stock-mutating tests were run against the shared Railway database.
