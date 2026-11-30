# Security hardening status — 2026-11-30

This change establishes CI security checks only. It does **not** make the API safe
for public use or production and does not close the critical application-layer
findings in `SECURITY_AUDIT.md`.

## Added in this change

- Backend Maven `clean verify` on pull requests and pushes to `main`.
- CodeQL static analysis for Java/Kotlin.
- Dependency Review on pull requests, failing on High or Critical severity.
- These workflows use read-only repository permissions except CodeQL's required
  security-events write permission.

## Still open — release blockers

| Finding | Status | Required work |
|---|---|---|
| SEC-001 Authentication/session | OPEN — Critical | Spring Security, Argon2id, server-side sessions, idle/absolute expiry, login/logout and auth tests |
| SEC-002 Tenant isolation | OPEN — Critical | Business/account model, additive tenant migration, tenant-scoped queries/constraints and two-tenant tests |
| SEC-003 RBAC | OPEN — High | Role model and endpoint/method authorization matrix with least-privilege tests |
| SEC-004 CSRF/CORS/cookies | OPEN — High | Angular-compatible CSRF, strict origin allowlist, secure cookie flags and integration tests |
| SEC-005 Validation/idempotency | OPEN — High | Bean Validation, domain bounds, idempotency keys/unique constraints and replay/rollback tests |
| SEC-006 Operations | PARTIAL | CI SAST/dependency review added; secret scanning enablement, rate limiting and audit events remain open |

## Required GitHub repository settings

Enable GitHub secret scanning and push protection for this repository if the plan
supports them. Configure branch protection for `main` to require the security
workflows and review before merge. Workflow presence alone does not enable these
repository-level controls.

## Verification boundary

No production or Railway database was mutated. No stock-changing endpoint was
called. Passing CI checks is not a penetration test and is not a release approval.
