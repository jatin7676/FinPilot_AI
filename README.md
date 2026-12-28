# FinPilot AI

FinPilot AI is a personal financial planning, product comparison, and investment research platform for India. It is decision support: it does not execute trades, purchase products, transfer money, or hold assets.

The repository is a monorepo with independently runnable applications:

- `apps/web` — React, Vite, and TypeScript
- `apps/api` — Java and Spring Boot modular monolith
- PostgreSQL — local development database through Docker Compose

See [PRD.md](PRD.md) for requirements and [plan.md](plan.md) for phase scope, checks, and approval gates.

## Prerequisites

- Java 21 or newer (the API targets Java 21)
- Maven 3.6.3 or newer, or use the Maven wrapper in `apps/api`
- Node.js 22.12 or newer and npm
- Docker Desktop with Docker Compose

## Local setup

1. Copy `.env.example` to `.env`. For Neon, set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` from the Neon connection details, using the unpooled host and `sslmode=require`. For a local Docker database, use the `localhost` defaults and set `LOCAL_POSTGRES_PASSWORD` to match `DB_PASSWORD`. `run-api.ps1` creates a private JWT signing secret in `.env` on first run if one is not present.
2. If using local PostgreSQL, start it from the repository root:

   ```powershell
   docker compose up -d postgres
   docker compose ps
   ```

3. Start the API from the repository root in a terminal (with either local Docker PostgreSQL or the configured Neon database available):

   ```powershell
   .\run-api.ps1
   ```

   The API listens on `http://localhost:8080`. Its database-backed health check is `GET /api/v1/health`; Spring Boot's health endpoint is `GET /actuator/health`. Flyway manages FinPilot's dedicated `finpilot` schema.

4. Start the frontend in another terminal:

   ```powershell
   cd apps/web
   npm install
   npm run dev
   ```

   Open `http://localhost:5173` to register or sign in, enter your financial profile, and manage goals. Set `VITE_API_BASE_URL` in `apps/web/.env.local` if the API uses a different URL.

## Phase checks

From `apps/web`, run `npm run build`. From `apps/api`, run `./mvnw test` (Windows: `mvnw.cmd test`). The API tests use an isolated in-memory test database; the application uses the configured PostgreSQL database.

## Phase 1 account flow

- Register with a valid email and a password of at least 10 characters.
- Profile and goal requests require the signed bearer token; profile and goals are scoped to that account.
- Sign out clears the current tab's session token. The token expires after 12 hours.
- Keep `.env` private. If `JWT_SECRET` is lost or changed, existing sessions will need to sign in again.

## Phase 2 financial scenarios

After signing in, the dashboard shows a deterministic financial summary and calculators. The summary treats monthly debt obligations as additional to monthly expenses, uses monthly expenses as a proxy for essential expenses, and defaults to a six-month emergency-fund target. You can choose a target from 1 to 24 months through the API.

- Goal projections assume no investment return or inflation and contributions at month-end. Savings are allocated to that scenario only; do not count the same savings toward multiple goals.
- FD scenarios use a nominal annual rate divided by four, compounded at each whole quarter. Tenure must be a multiple of three months. The starting rate is ICICI Bank's published 6.25% general-customer rate for 1 year to 389 days (under ₹3 crore, with premature withdrawal), effective 5 October 2026. It is an attributed snapshot, not a live feed; bank rates vary by tenure and deposit terms, and users can enter a different rate. Taxes, fees, and premature-withdrawal rules are excluded from the estimate.
- SIP scenarios use a hypothetical nominal annual return divided by twelve, compounded monthly, with month-end contributions. The 12% starting assumption is illustrative, not a bank rate, scheme return, forecast, or guarantee. The UI links to AMFI for daily NAV lookup; it does not embed NAV data.
- All displayed money results are calculated by the API with Java `BigDecimal` and rounded to paise using HALF_UP. The frontend displays returned results and does not recalculate them.

The authenticated endpoints and request/response schemas are documented in `packages/api-contracts/openapi.yaml`.

## Phase 3 sample catalogue

Flyway creates the catalogue tables, then the API imports `apps/api/src/main/resources/catalogue/sample-products.json` at startup. The importer validates the full file before writing, rejects duplicate slugs and duplicate mutual-fund scheme/plan/option variants, and updates records by slug so repeated starts are idempotent. All bundled providers, products, dates, and source labels are synthetic demonstration data. The importer does not fetch external sources.

The authenticated `GET /api/v1/catalogue/products` endpoint supports `type`, `q`, `page`, and `size`; `GET /api/v1/catalogue/products/{slug}` returns a detail record; and `POST /api/v1/catalogue/products/compare` compares two to four distinct slugs. Comparison returns supported fields as-is, preserves missing values, and does not rank products. `SAMPLE` labels synthetic data, `MISSING` means no observation time, and non-synthetic records are `STALE` after 30 days or `CURRENT` otherwise. Each result exposes source, publication/observation, and ingestion metadata.

## Phase 4 mutual-fund research

Product Research now reads scheme metadata and NAV history from the mfnav.in API. Its default catalogue selects up to 30 active Direct Growth schemes across large-, mid-, and small-cap categories where provider coverage allows. The selection is alphabetical by fund house and scheme name, not a ranking. Confirm live SIP availability and minimums with the scheme provider.

Set `MFNAV_BASE_URL` to override the provider base URL; it defaults to `https://mfnav.in`. Provider terms and methodology are linked in the UI. The provider describes its NAV source as AMFI and permits commercial use under its published terms. NAV is daily, not intraday. Detail views calculate NAV-only CAGR and total return for available 1-, 3-, and 5-year periods, plus a separate standardized historical SIP illustration (₹5,000 on the first available NAV on/after each month's first day, within seven days). A performance period requires NAV observations on at least 90% of weekdays; weekends are excluded and holidays are not separately modeled. IDCW payouts, taxes, and exit loads are excluded. The SIP illustration is not an investor account result or a forecast.

## Phase 5 assistant

The authenticated `POST /api/v1/assistant` endpoint accepts a message up to 2,000 characters and returns a conversation ID plus a structured answer, assumptions, sources, warnings, clarification question, and run metadata. Send the returned `conversationId` with follow-up requests to continue the current chat. Context is held only in server memory: up to six recent exchanges and 8,000 characters, scoped to the signed-in user, and removed after 30 minutes of inactivity or when the user starts a new chat. It is lost when the API process restarts and is never stored in a database or browser storage. The assistant has request-scoped, read-only access to the signed-in user's financial summary, goal/FD/SIP calculators, and mutual-fund research. For investment and scheme queries, the API now fetches up to three category-matched Direct Growth examples and displays their available 1/3/5-year fund and SIP history, provider detail links, and an AMFI verification link alongside the model answer. It does not identify a personalized "best" investment or execute transactions. Current stock-price research is not available through the assistant tools. Tool calls are capped at four per request. User messages, prompts, and financial tool results are not written to application logs. Retrieval is not enabled because approved document ingestion is not implemented.

The assistant is disabled by default and uses Google Gemini Developer API through Spring AI. The default model is `gemini-3.1-flash-lite`; override it with `GEMINI_MODEL` if needed. It supports the tool calling and structured output used by this assistant.

Create a Gemini API key in Google AI Studio. Copy `.env.example` to `.env` if needed, then set `ASSISTANT_ENABLED=true` and `GEMINI_API_KEY` in the private root `.env`. Do not paste the key into chat or commit `.env`. The Gemini API free tier has limited model access and quotas. Google states that free-tier prompts and responses may be used to improve its products, so use synthetic data for free-tier testing; use an appropriate paid tier and review its terms before sending real financial profile data.

Restart the API with `run-api.ps1` after configuring the key. The UI's Assistant page displays the current chat and its sources/assumptions, and provides a New chat action. Version-controlled assistant evaluation prompts are in `apps/api/src/test/resources/assistant-evals.json`; run them manually against the selected model and review the results before enabling the assistant for users.

## Configuration

`.env.example` documents local configuration. The API process reads its database settings from environment variables; the PowerShell commands above load them from the root `.env`. Do not commit `.env`, real credentials, or real personal financial data. Financial data fixtures must be synthetic and labelled as sample data.
