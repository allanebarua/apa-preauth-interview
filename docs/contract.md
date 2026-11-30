# Contract: Pre-authorization requests

A hospital asks the insurer to approve a procedure before performing it. Both halves build against this file; change it first, then the code.

Backend package: `ke.apa.api.preauth`. Frontend feature name: `preauth`.

## Entity: `PreauthRequest`

| Field            | JSON type          | Required on submit | Notes                                                                    |
| ---------------- | ------------------ | ------------------ | ------------------------------------------------------------------------ |
| `id`             | number             | server             | Generated.                                                               |
| `hospitalPreauthReference`      | string             | yes                | Hospital's own reference. Unique **per hospital** (with `hospitalName`). Trimmed, 1–50 chars. Case-sensitive.   |
| `memberNumber`   | string             | yes                | Trimmed, 1–30 chars.                                                     |
| `hospitalName`   | string             | yes                | Trimmed, 1–120 chars.                                                    |
| `procedure`      | string             | yes                | Trimmed, 1–200 chars.                                                    |
| `estimatedCost`  | number             | yes                | KES. `> 0`, at most 2 decimal places, at most 12 integer digits.         |
| `status`         | `PreauthStatus`    | server             | Set on submit, then only via approve/decline.                            |
| `declineReason`  | string \| null     | server             | Set only when `DECLINED`. Trimmed, 1–500 chars.                          |
| `createdAt`      | string (ISO-8601)  | server             | UTC instant, e.g. `2026-11-30T09:15:00Z`.                                |
| `decidedAt`      | string \| null     | server             | Set when status becomes `APPROVED` or `DECLINED` (including auto-approve). |
| `autoApproved`   | boolean            | server             | `true` only when approved on submit by the threshold rule.               |

Storage: `estimatedCost` is `BigDecimal(14,2)`; the pair (`hospitalName`, `hospitalPreauthReference`) has a unique constraint (`uk_preauth_hospital_reference`); neither column is unique on its own; the entity has a `@Version` column (not exposed) for optimistic locking.

### Enum `PreauthStatus`

`PENDING`, `APPROVED`, `DECLINED`

| From       | To         | How                         |
| ---------- | ---------- | --------------------------- |
| (new)      | `APPROVED` | Submit with cost < 50,000   |
| (new)      | `PENDING`  | Submit with cost ≥ 50,000   |
| `PENDING`  | `APPROVED` | `POST .../{id}/approve`     |
| `PENDING`  | `DECLINED` | `POST .../{id}/decline`     |
| `APPROVED` | —          | Final                       |
| `DECLINED` | —          | Final                       |

`PreauthStatus.canMoveTo(target)` holds this table; the entity's `approve()` / `decline(reason)` call it.

## Endpoints

Base path: `/api/preauth-requests`. All bodies are JSON; errors are `application/problem+json` per the shared contract (`title, status, detail, requestId, errors?`).

### Response body (`PreauthRequestResponse`)

```json
{
  "id": 1,
  "hospitalPreauthReference": "KNH-2026-000123",
  "memberNumber": "APA-778812",
  "hospitalName": "Kenyatta National Hospital",
  "procedure": "Knee arthroscopy",
  "estimatedCost": 185000.00,
  "status": "PENDING",
  "declineReason": null,
  "autoApproved": false,
  "createdAt": "2026-11-30T09:15:00Z",
  "decidedAt": null
}
```

### 1. Submit — `POST /api/preauth-requests`

Request:

```json
{
  "hospitalPreauthReference": "KNH-2026-000123",
  "memberNumber": "APA-778812",
  "hospitalName": "Kenyatta National Hospital",
  "procedure": "Knee arthroscopy",
  "estimatedCost": 185000.00
}
```

| Outcome                                   | Status | Body                         | Headers                               |
| ----------------------------------------- | ------ | ---------------------------- | ------------------------------------- |
| New request created                       | `201`  | `PreauthRequestResponse`     | `Location: /api/preauth-requests/{id}` |
| same `hospitalName` + `hospitalPreauthReference` already exists (retry) | `200`  | the **existing** request, unchanged | `Location: /api/preauth-requests/{id}` |
| Validation failure                        | `400`  | problem, `errors.<field>`    |                                       |
| Malformed JSON / non-numeric cost         | `400`  | problem, no `errors`         |                                       |

A retry is matched on `hospitalName` + `hospitalPreauthReference` (both trimmed, compared exactly). It returns the stored request as-is, whatever the other fields say; the existing request is never updated by a resubmit. The same reference from a different hospital name is a new request (`201`).

### 2. List — `GET /api/preauth-requests?status={status}`

- `status` optional; one of `PENDING`, `APPROVED`, `DECLINED`. Omitted → all.
- Sorted by `createdAt` descending (newest first), then `id` descending.
- No pagination in this slice.

| Outcome                | Status | Body                           |
| ---------------------- | ------ | ------------------------------ |
| OK (possibly empty)    | `200`  | `PreauthRequestResponse[]`     |
| Unknown `status` value | `400`  | problem                        |

### 3. Get by id — `GET /api/preauth-requests/{id}`

| Outcome   | Status | Body                       |
| --------- | ------ | -------------------------- |
| Found     | `200`  | `PreauthRequestResponse`   |
| Not found | `404`  | problem, `detail: "Pre-authorization request {id} not found"` |

### 4. Approve — `POST /api/preauth-requests/{id}/approve`

No request body.

| Outcome                         | Status | Body                                                                 |
| ------------------------------- | ------ | -------------------------------------------------------------------- |
| Was `PENDING`                   | `200`  | updated `PreauthRequestResponse` (`APPROVED`, `decidedAt` set)       |
| Not found                       | `404`  | problem                                                              |
| Already `APPROVED` / `DECLINED` | `409`  | problem, `detail: "Request is already APPROVED and can't change"` (or `DECLINED`) |
| Concurrent decision won first   | `409`  | problem (optimistic lock)                                            |

### 5. Decline — `POST /api/preauth-requests/{id}/decline`

```json
{ "reason": "Procedure not covered under the member's plan" }
```

| Outcome                         | Status | Body                                                                     |
| ------------------------------- | ------ | ------------------------------------------------------------------------ |
| Was `PENDING`                   | `200`  | updated `PreauthRequestResponse` (`DECLINED`, `declineReason`, `decidedAt`) |
| Missing / blank / too long reason | `400` | problem, `errors.reason`                                                |
| Not found                       | `404`  | problem                                                                  |
| Already decided                 | `409`  | problem                                                                  |

Order of checks: body validation (400) → existence (404) → state (409).

## Rules and boundary tests

| Rule | Test values → expected |
| ---- | ---------------------- |
| Auto-approve threshold is **strictly under** KES 50,000 | `49999.99` → `APPROVED`, `autoApproved: true`, `decidedAt` set · `50000.00` → `PENDING` · `50000.01` → `PENDING` · `0.01` → `APPROVED` |
| Cost must be positive | `0` → 400 `errors.estimatedCost` · `-1` → 400 · missing → 400 |
| Cost precision | `100.123` → 400 · `100.12` → OK · `999999999999.99` → OK · `1000000000000.00` → 400 |
| Required strings | missing, `""`, `"   "` → 400 `errors.<field>` for each of `hospitalPreauthReference`, `memberNumber`, `hospitalName`, `procedure` |
| Max lengths | `hospitalPreauthReference` 50 OK / 51 → 400 · `memberNumber` 30 / 31 · `hospitalName` 120 / 121 · `procedure` 200 / 201 · `reason` 500 / 501 |
| Strings are trimmed before storing and uniqueness checks | `" KNH-1 "` then `"KNH-1"` → second returns 200 with the first's id |
| Hospital + reference is unique; retry returns existing | Same hospital + reference twice → 201 then 200, same `id`, list has one row · Same hospital + reference, different cost → 200, stored cost unchanged · Retry of a request that has since been declined → 200 with `DECLINED` · Same reference, different `hospitalName` → 201, new `id`; each hospital's retry then returns its own request |
| Two simultaneous submits with the same hospital + reference | Unique constraint catches the loser; service re-reads and returns the existing one (200), not a 409/500 |
| Comparison is exact and case-sensitive | `"knh-1"` and `"KNH-1"` are two different requests · `"Kenyatta National Hospital"` and `"kenyatta national hospital"` are two different hospitals |
| Decline needs a reason | `{}` → 400 `errors.reason` · `{"reason":"  "}` → 400 · `{"reason":"Not covered"}` → 200 |
| Decided requests are final | approve an `APPROVED` → 409 · decline an `APPROVED` (incl. auto-approved) → 409 · approve a `DECLINED` → 409 · decline a `DECLINED` → 409 |
| Status filter | `?status=PENDING` returns only pending · no param returns all · `?status=pending` or `?status=FOO` → 400 |
| Unknown id | GET / approve / decline `999999` → 404 |

Unit-test `PreauthStatus.canMoveTo` and the threshold decision without Spring.

Seeder: three records through the service: one auto-approved (e.g. KES 12,500 outpatient MRI), one `PENDING` (KES 185,000 knee arthroscopy), one `DECLINED` (KES 320,000 with a reason).

## Screens

Routes and views in `web/src/views/`. Status badge tones (via `StatusBadge`): `PENDING` → `warning`, `APPROVED` → `success`, `DECLINED` → `danger`. Money shown as `KES 185,000.00` (`Intl.NumberFormat('en-KE', { style: 'currency', currency: 'KES', currencyDisplay: 'code' })`).

### List — `/preauth` (`PreauthListView.vue`)

- Status filter: All / Pending / Approved / Declined. Stored in the query string (`?status=PENDING`) so it survives reload and back; changing it aborts the in-flight fetch.
- Table (in `.table-wrap`): reference, member number, hospital, procedure, estimated cost (right-aligned), status badge, created date. Row links to detail.
- "New request" button → submit form.
- States via `AsyncState`: loading, error with retry and request id, empty ("No requests" / "No pending requests").

### Submit — `/preauth/new` (`PreauthCreateView.vue`)

- Fields (each in `FormField`): request reference, member number, hospital name, procedure, estimated cost (KES, numeric, step 0.01).
- Hint under cost: "Requests under KES 50,000 are approved automatically."
- Submit disabled while in flight. Field errors from `ApiError.fieldErrors`; other errors shown above the button with the request id.
- On `201` or `200`: navigate to the detail page. On `200` show a notice there: "This hospital has already submitted this reference. Showing it; nothing was changed." (pass via a query flag, e.g. `?existing=1`).

### Detail — `/preauth/:id` (`PreauthDetailView.vue`)

- Shows every field, status badge, "Auto-approved" note when `autoApproved`, decided date, decline reason when declined.
- When `PENDING`: **Approve** and **Decline** buttons.
  - Approve: confirm, then call approve; on success update the page in place.
  - Decline: reveals a required reason textarea (`FormField`) and a "Confirm decline" button; client-side blank check, server `errors.reason` shown on the field.
  - Both buttons disabled while either action is in flight.
- When decided: no action buttons.
- `409` (someone else decided first): show the message and reload the request so the page shows the real status.
- `404`: "Request not found" with a link back to the list.
