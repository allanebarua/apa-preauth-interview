# Pre-authorization Requests

![CI](../../actions/workflows/ci.yml/badge.svg)

Before a procedure, a hospital asks the insurer to approve it. Hospitals submit a pre-authorization request (member number, hospital, procedure, estimated cost in KES and their own reference); requests under KES 50,000 are approved on the spot, and everything else waits for an insurer reviewer to approve or decline it with a reason. Hospitals can safely resend a submit: the same hospital and reference return the request already on file instead of creating a duplicate.

## What's built

- [x] **Submit** `POST /api/preauth-requests` with a form at `/preauth/new`: field-level validation errors, auto-approval under KES 50,000, idempotent resubmits (lands on the existing request with a notice).
- [x] **List** `GET /api/preauth-requests?status=` with a page at `/preauth`: status filter kept in the URL, status badges that tell auto-approval from reviewer approval, sticky reference column on narrow screens.
- [x] **Detail and decision** `GET /api/preauth-requests/{id}`, `POST …/{id}/approve`, `POST …/{id}/decline` with a page at `/preauth/:id`: approve with confirmation, decline with a required reason, final decisions, and a reload when someone else decided first.
- [x] Seeded sample data, generated TypeScript types from the OpenAPI spec, backend and frontend tests in CI.

The contract both halves are built against is [`docs/contract.md`](docs/contract.md); the approved mockup is [`docs/design/screens.html`](docs/design/screens.html) with its rationale in [`docs/design/README.md`](docs/design/README.md).

## Architecture

```mermaid
flowchart LR
    U[User / installed PWA] --> W["Vue 3 PWA<br/>web/"]
    W -->|"/api (JSON)"| A["Spring Boot API<br/>api/"]
    A --> D[("H2 in-memory<br/>(Postgres-ready via JPA)")]
    W -.->|"service worker cache<br/>(network-first GETs)"| W
```

| Layer | Stack |
|---|---|
| API | Spring Boot 4, Java 25, Spring Data JPA, Bean Validation, springdoc OpenAPI |
| Web | Vue 3, TypeScript, Vite, Vue Router, Pinia, vite-plugin-pwa |
| Quality | JUnit 5 + MockMvc, Vitest, Spotless, ESLint + Prettier, GitHub Actions |

## Running it

Requirements: Java 25, Node 24.

```bash
make setup   # install web dependencies
make dev     # API on :8080, web on :5173
```

- App: http://localhost:5173 (opens on the request list)
- API docs (Swagger UI): http://localhost:8080/docs
- Tests and checks: `make check`
- Container: `make docker`, then http://localhost:8080/docs

## API

Base path `/api/preauth-requests`. Request body fields: `hospitalPreauthReference`, `memberNumber`, `hospitalName`, `procedure`, `estimatedCost` (KES, > 0, up to 2 decimals). Responses add `id`, `status` (`PENDING` / `APPROVED` / `DECLINED`), `autoApproved`, `declineReason`, `createdAt`, `decidedAt`.

| Method | Path | Description | Success | Errors |
|---|---|---|---|---|
| `POST` | `/api/preauth-requests` | Submit a request. Under KES 50,000 → `APPROVED`, otherwise `PENDING`. | `201` + `Location` (new) · `200` + `Location` (same hospital and reference already submitted; stored request returned unchanged) | `400` validation (`errors.<field>`) or malformed JSON |
| `GET` | `/api/preauth-requests?status=` | List, newest first; optional status filter. | `200` | `400` unknown status |
| `GET` | `/api/preauth-requests/{id}` | One request. | `200` | `404` |
| `POST` | `/api/preauth-requests/{id}/approve` | Approve a pending request. No body. | `200` | `404` · `409` already decided, or decided concurrently |
| `POST` | `/api/preauth-requests/{id}/decline` | Decline a pending request: `{ "reason": "…" }` (required, ≤ 500 chars). | `200` | `400` (`errors.reason`) · `404` · `409` |

Errors use RFC 9457 problem details (`application/problem+json`) with per-field `errors` on validation failures, and a `requestId` that matches the `X-Request-Id` response header and the server logs. Checks run in the order 400 → 404 → 409.

## Design decisions

- **Contract first.** `docs/contract.md` fixed fields, status transitions, endpoints and boundary values before code; both halves and their tests were built from it, and the frontend types are generated from the running API so drift shows up as a type error.
- **Idempotent submit returns the original, not a 409.** The brief asks that a retry return the existing request, so a resubmit gets `200` with the stored request unchanged, even if other fields differ. This deliberately overrides the repo default of `409` on duplicates.
- **Uniqueness is hospital + reference.** A reference is the hospital's own number, so two hospitals may use the same one. The pair is a database unique constraint; two simultaneous submits of the same pair produce one row, and the loser gets the winner back (`200`), not an error. Names and references are compared exactly after trimming; a hospital id would make this robust to spelling differences (see Next steps).
- **Threshold is strictly under KES 50,000**, compared as `BigDecimal`. Auto-approved requests are marked `autoApproved` so the UI can show "Auto-approved" (outlined badge) apart from a reviewer's "Approved" (solid badge).
- **Decisions are final and race-safe.** Allowed transitions live on the status enum; a `@Version` column makes the second of two concurrent decisions fail with `409` instead of overwriting the first, and the detail page then reloads to show the real status.
- **Decline is two-step** (open reason box, then confirm) and approve asks for confirmation, so a stray tap can't decide a request.
- **Every error shows the request id**, so a user can quote it to support.
- **Mobile first.** Tables scroll inside their card with the reference column pinned; layout grids use `minmax(0, 1fr)` so wide content scrolls instead of stretching the page.
- Consistent problem-detail errors for every failure: [ADR 0001](docs/adr/0001-problem-details-errors.md)
- In-memory H2 for this exercise: [ADR 0002](docs/adr/0002-h2-for-the-assessment.md)

## How AI was used

See [AI.md](AI.md): the workflow, what was generated, and what was corrected after review.

## Next steps

- Open review findings (see AI.md, step 10): our own wording for validation and type-mismatch errors, finishing the reload before re-enabling buttons after a `409`, making the submit insert always use its own transaction, resetting detail state when the id changes, and the listed test gaps.
- Identify hospitals by id or code rather than free-text name, so uniqueness doesn't depend on spelling.
- Authentication and roles: hospitals submit, insurer reviewers decide (Spring Security, OAuth2 resource server).
- Postgres with Flyway migrations
- Pagination on the list endpoint
- End-to-end tests (Playwright) and view-level component tests
- Deployment: container image to a registry, then Kubernetes or a managed container platform
