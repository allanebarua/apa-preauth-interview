# Design: Pre-authorization requests

Mockup: [`screens.html`](screens.html). It links the app's real `web/src/assets/main.css` and copies the scoped styles of `App.vue`, `StatusBadge`, `FormField` and `AsyncState`, so what you see is what the Vue build will look like. Built against [`../contract.md`](../contract.md).

## Screens

| # | Screen | Route | Shows |
| - | ------ | ----- | ----- |
| 1 | List | `/preauth?status=` | Status filter, table of requests, "New request" |
| 2 | List: empty / error | `/preauth?status=DECLINED` | `AsyncState` empty text per filter; error with request id and retry |
| 3 | Submit | `/preauth/new` | Five fields, hints for reference and the KES 50,000 rule |
| 4 | Submit: errors | after a `400` | Per-field errors from `fieldErrors`, a summary line with the request id, button disabled while submitting |
| 5 | Detail: pending | `/preauth/:id` | Summary, fields, Approve / Decline… |
| 6 | Detail: declining | same, after "Decline…" | Required reason field, Confirm decline / Cancel |
| 7 | Detail: auto-approved | `/preauth/:id?existing=1` | Notice that this hospital already submitted the reference; "Approved automatically" panel |
| 7b | Detail: approved by reviewer | `/preauth/:id` | Solid "Approved" badge; "Approved after review" panel with the decision time |
| 8 | Detail: declined | `/preauth/:id` | Decline reason panel, no actions |
| 9 | Detail: conflict | after a `409` | Error banner, page reloaded with the real status |

## User flow

```
List ──"New request"──▶ Submit ──201──▶ Detail (approved if < 50k, else pending)
  ▲                        └──200──▶ Detail?existing=1 (the stored request, unchanged)
  │
  └──row link──▶ Detail (pending) ──Approve──▶ Detail (approved)
                       └──Decline…──▶ reason ──Confirm──▶ Detail (declined)
                       └──409──▶ banner + reload
```

The nav bar gets a "Pre-authorizations" link to the list.

## Design decisions

- **Filter as pill links, not a `<select>`.** Four options fit on one row on a phone, the current one is visible at a glance, and each pill is a plain link to `?status=…`, so back/forward and reload keep the filter.
- **Table on every width, first column sticky.** The convention is `.table-wrap` (sideways scroll on phones). The reference column is the row's link to the detail page and stays pinned to the left (`position: sticky`) while the rest scrolls, so you always know which row you're on.
- **Badge tones:** pending is amber (`warning`), approved is green (`success`), declined is red (`danger`). Labels come from `StatusBadge` ("Pending", not `PENDING`).
- **Auto-approved vs approved by a reviewer.** Both are `APPROVED`; `autoApproved` tells them apart. Reviewer approval is the solid green "Approved" badge; auto-approval is an outlined green "Auto-approved" badge, so they read as the same outcome but a different route. The detail panel says "Approved automatically … No one reviewed it" vs "Approved after review". The Approved filter shows both. Needs `StatusBadge` to accept an optional `label` override and an outline variant (a small change to the shared component).
- **Money** is right-aligned in tabular figures and formatted `KES 185,000.00` (`Intl.NumberFormat('en-KE', { style: 'currency', currency: 'KES', currencyDisplay: 'code' })`). On the detail page the amount is the largest text, because it's what the reviewer is deciding on.
- **The threshold is explained where it matters:** as a hint under the cost field, and on the detail page ("needs a decision" / "Approved automatically").
- **Decline is a two-step action.** "Decline…" (red outline) opens the reason box; "Confirm decline" (solid red) sends it. Approve is one click with a confirm dialog. Declining needs the extra step anyway for the reason, and it keeps a stray tap from declining a request.
- **The decision is final, and the page says so** before you act ("Once decided, it can't be changed"). Decided requests show a panel with the outcome (and the reason) instead of buttons.
- **Resubmits aren't errors.** A `200` from submit lands on the existing request with a blue notice, because the hospital's retry worked; it just didn't create anything new.
- **Every error shows the request id**, so users can quote it to support.
- **A `409` reloads the request** so the screen never shows stale buttons for a request someone else already decided.
- **Dates** are shown in local time as `30 Nov 2026, 09:15`.
