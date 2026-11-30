# AI-assisted development

Model and tools: Claude Code (CLI and JetBrains plugin), with IntelliJ's MCP server.

## Setup in this repo

- **Layered instructions:** `CLAUDE.md` (shared API contract and working rules), `api/CLAUDE.md` (Spring conventions), `web/CLAUDE.md` (Vue conventions). Each folder's file loads only when Claude works in that folder.
- **Commands** (`.claude/commands/`), one per workflow step:
  - `/plan` turns the brief into `docs/contract.md` and a plan, then stops for approval.
  - `/backend` builds the API to the contract in a background subagent.
  - `/design` makes a static HTML mockup for review; `/frontend` builds the approved mockup in Vue on mock data.
  - `/join` switches the frontend to the real API using generated types.
  - `/smoke` and `/review` verify; `/save` commits and pushes a step; `/ship` finishes docs and checks.
- **Backend subagent** (`.claude/agents/backend.md`): builds the API and tests to the contract while I work on the design.
- **Reviewer subagent** (`.claude/agents/reviewer.md`): a read-only reviewer with a Spring, Vue and security checklist. The session that wrote the code is not its only reviewer.
- **Guardrails** (`.claude/settings.json` hooks): web files are formatted after every AI edit, Java is formatted at the end of each turn, and CI enforces tests, lint and formatting on every push.
- **Typed contract:** frontend types are generated from the API's OpenAPI spec (`make gen-api`), so a changed endpoint breaks the frontend build, not the browser.

## Workflow

1. **Plan:** `/plan <brief>` writes the contract; I correct it before any code exists.
2. **Build in parallel:** `/backend` runs in the background while I critique the `/design` mockup, then `/frontend` builds it.
3. **Join:** `/join` connects the two halves; type errors show any drift from the contract.
4. **Verify and review:** `/smoke`, trying the app by hand, then `/review`. I check each finding myself and fix the real ones.
5. **Ship:** `/ship`. Each step ends with `/save`, so the history shows the process.

## Log

| # | Step | What AI produced | What I changed and why |
|---|---|---|---|
| 1 | Plan (`/plan`) | `docs/contract.md`: entity, status transitions, five endpoints, boundary-value rules table, three screens; flagged that the brief's "retry returns existing" conflicts with `api/CLAUDE.md`'s "409 on duplicate". | Renamed `reference` to `hospitalPreauthReference` so it's clear whose reference it is. Kept the brief's behaviour (200 with the existing request) over the repo default. |
| 2 | Backend (`/backend`, background subagent) | Entity, enum with `canMoveTo`, service, controller, DTOs, seeder, 90 tests including a forced insert race and an 8-thread duplicate submit; mapped optimistic-lock failures to 409 in the shared handler (they were falling through as 500). | Accepted. Reviewed its list of resolved ambiguities (trimming in DTO constructors, microsecond timestamps, `procedure_name` column). |
| 3 | Design (`/design`) | Static mockup of nine screen states on the real `main.css`, plus a design README. | Asked for a sticky first column on the list, and for auto-approval to look different from a reviewer's approval (outlined "Auto-approved" badge vs solid "Approved", separate detail panels). |
| 4 | Frontend (`/frontend`) | Three views, routes and nav on an in-memory mock that follows the contract's rules; `StatusBadge` gained `label`/`outline`; `describeError` helper; tests for the mock and the badge. | No changes at this step. AI corrected itself: en-KE currency formatting prints "Ksh", so it switched to the currency code to get "KES" as designed. |
| 5 | Uniqueness change | Moved the unique constraint from the reference alone to (hospital name, reference) across entity, repository, service, tests, mock, contract and UI copy. | My call: references are only unique within a hospital. AI fixed a test that only passed because it changed the hospital name, and flagged that free-text names make the key spelling-sensitive (left as a next step). |
| 6 | Join (`/join`) | Generated types, real `api.*` calls, deleted the mock. | The generated spec made every response field optional and didn't mark nullable ones: fixed on the **backend** with `@Schema` annotations so the spec matches the contract. Added `requestWithStatus` so the UI can tell 201 from 200. Fixed a test helper that reused one `Response` body. |
| 7 | Landing page | Root `/` redirects to the request list; removed the starter health-check page. | I found the app still opened on the shell's health page after `make dev`. |
| 8 | Horizontal scroll | Diagnosed grid columns growing to the table's width; changed `.stack`/`.grid` to `minmax(0, 1fr)`; verified at 375px in headless Chrome via iframes. | I reported the page scrolling sideways. AI's first screenshots were misleading (headless Chrome has a minimum window width), and it switched to iframes to check properly. |
| 9 | Smoke (`/smoke`) | Not run in this session; the API is covered by MockMvc tests. | — |
| 10 | Review (`/review`, reviewer subagent) | Six findings, none high-severity: detail state kept across id changes, default validation wording, Spring's type-mismatch text echoing input, 409 reload re-enabling buttons, submit race assuming no outer transaction, and test gaps. | All judged valid; none fixed yet (listed under Next steps in the README). The detail-state issue was down-ranked because no in-app link goes from one detail page to another. |
| 11 | Ship (`/shipme`) | README, this log, `make check`, commit and push. |  |
