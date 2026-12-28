# FinPilot AI implementation plan

## Project baseline

- **Product:** Personal financial planning, product comparison, and investment research for India.
- **Repository:** One monorepo rooted at this repository. Frontend and backend remain independently runnable.
- **Frontend:** React, Vite, and TypeScript (`apps/web`, npm).
- **Backend:** Java and Spring Boot (`apps/api`, Maven), built as a modular monolith.
- **Database:** PostgreSQL with versioned migrations.
- **AI:** Spring AI and optional Ollama, introduced only after deterministic financial services and validated product data exist.
- **Boundary:** FinPilot provides decision support and research. It never executes trades, purchases products, transfers funds, or holds assets.
- **Data rule:** Synthetic/sample data is labelled as such. Financial facts require provenance and observation dates.

## Delivery rules

1. Work on one phase at a time. Do not begin the next phase until the user explicitly approves it.
2. At the end of each phase, run the phase's stated checks, report commands and results, and list any manual checks that remain.
3. If checks fail, fix the current phase and rerun its checks before requesting approval for the next phase.
4. Keep implementation scoped to the current phase. Update this plan and the PRD if agreed scope changes.
5. Do not add empty module scaffolding for future features.
6. Keep financial calculations deterministic, use `BigDecimal` for Java money arithmetic, and test formula assumptions and edge cases.
7. Do not present sample data as live data or LLM output as verified financial fact.

## Phases and exit criteria

### Planning (completed before implementation)

- [x] Record the product requirements in `PRD.md`.
- [x] Record the implementation sequence, approval gates, and phase checks in `plan.md`.
- [x] Review the plan and approve Phase 0.

### Phase 0 — Monorepo and local development foundation (complete)

**Scope**

- Establish the monorepo layout with independently runnable `apps/web` and `apps/api` projects.
- Bootstrap React/Vite/TypeScript and Spring Boot/Maven.
- Add PostgreSQL local development configuration, migrations support, `.env.example`, and secret-safe `.gitignore` rules.
- Add API health endpoint, consistent basic error handling, and initial OpenAPI contract.
- Document local setup and run commands.

**Checks**

- Frontend dependency install and production build.
- Backend Maven test/build and health endpoint check.
- Start PostgreSQL and API using the documented local setup; verify API database connectivity and health response.
- Verify the frontend can reach the API health endpoint.
- Review repository status to ensure no real secrets or generated build artifacts were added.

**Exit criteria**: A developer can follow the documentation to run the frontend, backend, and database locally; frontend-to-backend communication works; the API connects to PostgreSQL.

**Human check**: Confirm the local setup works on the developer's machine and that the chosen Java, Node, and Docker versions are available.

### Phase 1 — Authentication, profile, and goals (complete and reviewed)

**Scope**

- Registration/login with password hashing and authenticated API access.
- User profile fields for income, expenses, savings, employment, and liabilities needed for the MVP.
- Optional profile context for name, location, age range, employer and work details, and household dependents; avoid collecting identity numbers or exact birth dates.
- Goal create/read/update/delete with ownership enforcement.
- React onboarding and dashboard shell.

**Checks**

- [x] Backend unit and integration tests for authentication, validation, profile, and goal operations.
- [x] Authorization tests proving one user cannot read or modify another user's data.
- [x] Frontend production build.
- [x] Browser walkthrough of registration, sign-in, onboarding, profile editing, goal editing, and sign-out (reviewed by user).

**Exit criteria**: A user can register, sign in, manage their own profile and goals, and cannot access another user's records.

**Human check**: Walk through registration, sign-in, onboarding, profile editing, goal editing, and sign-out in a browser.

### Phase 2 — Deterministic financial engine

**Scope**

- Monthly surplus and financial-health summary.
- Emergency-fund target and coverage.
- Goal feasibility and savings timeline.
- FD and SIP scenario calculators with visible assumptions and rounding conventions.
- Authenticated, per-user tracking for existing FD and mutual-fund contributions, with edit/delete controls and clear separation from scenario calculators; one-time mutual-fund amounts are labelled lump sum.

**Checks**

- [x] JUnit tests for normal, boundary, invalid, zero, negative, and large inputs; verify rounding and compounding/timing assumptions.
- [x] API validation and authorization tests; frontend production build. Financial arithmetic remains in the API, so the frontend presents API results and assumptions without duplicate calculator formulas.
- [x] Compare representative outputs against independently calculated reference examples.
- [x] Browser review of summary, calculator input validation, displayed outputs, and assumption text (reviewed by user).

**Exit criteria**: Financial scenarios work without AI, expose assumptions, and pass deterministic tests.

**Human check**: User reviewed calculator labels and assumptions, and confirmed representative outputs.

### Phase 3 — Product catalogue and data provenance

**Scope**

- Product and mutual-fund scheme metadata model, migrations, and sample import path.
- Source, observation/publication time, ingestion time, and freshness/status metadata.
- Product list/detail and comparison services/UI using explicitly labelled sample data.
- FD calculator starts from a dated official bank-rate reference and lets users enter their own bank's rate; mutual-fund data links to official sources while data-reuse terms are checked.

**Checks**

- [x] Tests for import validation, duplicate/invalid records, freshness labels, and comparison rules.
- [x] API and UI checks for source/status disclosure and missing data.
- [x] Confirm the bundled sample dataset is synthetic and is never labelled live.
- [x] Review dated FD rate source, editable-rate behavior, SIP assumption labels, and official NAV links (reviewed by user).
- [x] Browser review of catalogue source labels, dates, freshness/sample badges, missing fields, and comparisons (reviewed by user).

**Exit criteria**: Users can browse and compare available catalogue records and see their source and freshness status.

**Human check**: User reviewed source labels, dates, sample-data notices, bank-rate behavior, SIP assumptions, and NAV links before Phase 4.

### Phase 4 — Research and external links

**Scope**

- A searchable catalogue of up to 30 representative mutual-fund schemes for SIP research, grouped across large-cap, mid-cap, and small-cap categories where provider coverage allows. Do not rank records or claim every scheme is SIP-eligible; users confirm current SIP availability and minimums with the fund house.
- Search and filter schemes by name, fund house, category, plan, and option; provide a dedicated detail view for each scheme.
- Show sourced scheme details and historical performance, including 3-, 4-, and 5-year views where NAV coverage permits. Build charts and annualized fund-performance metrics deterministically from approved historical data; expose source and as-of date and preserve missing values.
- Keep scheme performance separate from a SIP scenario: any historical SIP-investor return must state its contribution schedule and be calculated separately from NAV history.
- Initial stock and IPO research records only where validated source data is available.
- External provider destinations with verification metadata and clear destination disclosures.
- Use real scheme names for verified records. Keep synthetic records visibly marked as sample data; avoid putting “Demo” in a real scheme name.
- Phase 5 AI may help users search and understand this approved catalogue, but it is not a source of fund facts or performance values.

**Checks**

- [x] API tests for representative selection, scheme search filters, available 3-/4-/5-year metrics, deterministic chart series, and missing historical coverage.
- [x] Authenticated live API smoke check against mfnav.in: catalogue returns 30 schemes, name search returns matches, and a selected scheme detail returns NAV and performance history.
- [x] Frontend production build for search/filter controls, detail views, chart display, comparison presentation, source links, and missing-value states.
- [x] Browser review of scheme search/filtering, details, comparison, performance labels, outbound destinations, and risk disclosures (confirmed by user).
- [x] Validate category coverage, metric definitions, historical NAV coverage, and source-use terms. The app uses mfnav.in's permitted API rather than directly scraping AMFI, and shows provider and upstream-source attribution.
- [x] Manual review of outbound destinations and explanatory risk/disclosure text (confirmed by user).

**Exit criteria**: Research screens present sourced facts, limitations, and risks; external links are clearly identified and do not execute actions inside FinPilot.

**Human check**: Review scheme search, details, comparisons, source links, and risk disclosures in a browser. Source-use terms have been checked.

### Phase 5 — Assistant and retrieval

**Scope**

- Spring AI integration with configurable model and optional local Ollama runtime.
- One bounded orchestrator with allowlisted Java tools for already implemented services.
- Structured answers with assumptions, sources, warnings, and clarification requests.
- Retrieval from approved, provenance-tracked documents only when ingestion is implemented.
- Tool-call limits, validation, permission checks, and agent-run metadata.

**Checks**

- [x] Tests for allowlisted tool arguments and signed-in user binding, structured response validation, disabled/model failure handling, bounded tool execution configuration, and source handling.
- [x] Version-controlled agent evaluation cases for clarification, stale/missing data, unsupported claims, prompt injection, and refusal of guarantees.
- [ ] Add a Gemini API key locally and review sample conversations/evaluation cases with the selected Gemini model.

**Exit criteria**: Natural-language requests invoke only approved services and return validated explanations grounded in their results and available sources.

**Human check**: Review sample conversations for understandable explanations, appropriate uncertainty, source quality, and no implied trade execution or guaranteed returns.

### Phase 6 — Hardening and reproducible demo

**Scope**

- Complete security, integration, and end-to-end coverage for the MVP journey.
- Operational logging that avoids unnecessary sensitive financial data, rate limits, error handling, and backup guidance.
- Docker-based local setup, synthetic demo scenario, and architecture/API/data/security documentation.
- Review currently applicable hosting, model, and data-source terms before selecting external services.

**Checks**

- Run the full backend, frontend, integration, authorization, and agent evaluation suites.
- Reproduce the documented demo from a clean setup.
- Review repository for secrets, real personal financial data, and misleading live-data claims.

**Exit criteria**: Another developer can reproduce the MVP locally and complete the documented demo without any investment transaction occurring inside FinPilot.

**Human check**: Fresh-machine setup and complete demo walkthrough; legal/compliance review before any public launch or personalized securities recommendation/distribution/referral activity.

## Current checkpoint

Phases 0–4 are complete. The user confirmed Phase 4's browser review and external-link/disclosure review. Phase 5 implementation and automated checks are complete: Spring AI uses the configurable Gemini Developer API model (default `gemini-3.1-flash-lite`), and the authenticated UI/API expose structured responses backed only by request-scoped read-only financial and mutual-fund tools. The user configured a Gemini API key and enabled the assistant locally; multi-turn browser review remains before Phase 5 is complete. Investment questions now trigger server-side fetches and display up to three sourced scheme cards with 1/3/5-year NAV and SIP history plus an AMFI verification link; no personalized best-buy list is produced. Stock market data integration remains out of scope until an approved source is selected. Follow-up chat context is process-local, capped at six exchanges or 8,000 characters, expires after 30 minutes of inactivity, and is scoped to the signed-in account. Retrieval is deferred until approved document ingestion exists.
