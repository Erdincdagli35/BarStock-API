# BüfeStock QA test matrix

Scope: backend inventory API and dashboard/reporting API currently on `main`.
This is a test plan plus the small automated validation baseline in
`InventoryControllerValidationTest`. It is not a claim that every scenario below
has already been executed.

## Automated checks in this change

| ID | Scenario | Expected result | Status |
|---|---|---|---|
| VAL-001 | Create category with blank name | HTTP 400; no database interaction | Added |
| VAL-002 | Create product with blank SKU | HTTP 400; no database interaction | Added |
| VAL-003 | Create product with unsupported base unit | HTTP 400; no database interaction | Added |
| VAL-004 | Create sale with zero quantity | HTTP 400; no database interaction | Added |
| BUILD-001 | Maven `clean verify` | All tests compile and pass | Run by CI/Railway after branch push |

## Required API regression scenarios

| ID | Area | Scenario | Expected result | Execution |
|---|---|---|---|---|
| CAT-001 | Categories | Create valid category; list categories | Created item appears once | Pending |
| PRD-001 | Products | Create ML, G and PCS products | Base units persist exactly | Pending |
| PRD-002 | Packaging | Product-specific bottle and case factors | Other products' packaging IDs are rejected | Pending |
| PRD-003 | Opening stock | Negative opening stock | Request rejected and transaction rolls back | Pending |
| RCV-001 | Receipt | Full delivery | Only received base quantity increases stock | Pending |
| RCV-002 | Receipt | Partial delivery | Status PARTIAL; only actual received quantity increases stock | Pending |
| RCV-003 | Receipt | Received quantity exceeds expected | HTTP 400; no receipt or stock mutation | Pending |
| RCV-004 | Receipt | Packaging unit belongs to another product | HTTP 400; transaction rolls back | Pending |
| RCV-005 | Receipt | Retry same invoice/request | Must not duplicate stock (idempotency requirement; currently not guaranteed) | Blocked |
| TRF-001 | Transfer | Warehouse to BAR | Source decreases and destination increases by equal base quantity | Pending |
| TRF-002 | Transfer | Same source and destination | HTTP 400; no stock mutation | Pending |
| TRF-003 | Transfer | Insufficient source stock | HTTP 409; entire transfer rolls back | Pending |
| REC-001 | Recipe | Save positive ingredient quantities | Recipe can be read/used for sale | Pending |
| REC-002 | Recipe | Empty, zero, negative or duplicate ingredients | Reject invalid recipe without losing previous valid recipe | Pending |
| SAL-001 | Sale | Sale with multiple ingredients and enough stock | All ingredients deducted in base units | Pending |
| SAL-002 | Sale | Insufficient stock for one ingredient | HTTP 409; sale and all ingredient deductions roll back | Pending |
| SAL-003 | Sale | FEFO across expiry batches | Earliest-expiry batch is consumed first | Pending |
| CNT-001 | Count | Start count | Expected balances are snapshotted by location | Pending |
| CNT-002 | Count | Counted quantity above/below expected | Difference and adjustment movement are correct | Pending |
| CNT-003 | Count | Missing, duplicate or negative count line | Reject; count remains open and stock unchanged | Pending |
| CNT-004 | Count | Complete same count twice | Second completion is rejected | Pending |
| DSH-001 | Dashboard | Empty, critical and healthy products | KPI counts match product balances | Pending |
| RPT-001 | Report | Stock value | Base quantity × EUR cost per base unit | Pending |
| MOV-001 | Movements | Receipt, transfer, sale and count adjustments | Correct movement type, quantity, location and reference | Pending |

## Test execution policy

- Never run mutating test cases against the shared Development or production database.
- Use an isolated disposable PostgreSQL database for integration tests.
- Verify transaction rollback by checking both business rows and stock batch balances.
- Run `mvn -B clean verify` for backend changes.
- FE workflows require a separate browser/API contract smoke test; a successful image build alone is not an end-to-end test.
- Record environment, commit SHA, command, result and timestamp for every executed test.

## Known test coverage gaps

- Current repository has only a route-registration smoke test plus the validation tests added in this PR.
- Inventory operations are JDBC-heavy and currently lack isolated PostgreSQL integration tests.
- Concurrency, duplicate invoice replay, cross-business access and authorization tests are not implemented.
