# FinPilot AI — Product Requirements Document

**Status:** Initial product requirements for phased MVP implementation  
**Primary market:** India  
**Product type:** Personal financial planning, product comparison, and investment research platform

## 1. Product summary

FinPilot AI helps people, especially freshers and first-job professionals, understand their financial position, plan goals, compare financial products, and research investments. Users can review evidence and, when they choose, follow a clearly identified external provider link.

FinPilot is a decision-support and research platform. It does not execute trades, purchase or book financial products, transfer money, provide custody, or hold customer funds.

## 2. Problem and target users

People starting their financial lives often have fragmented information about income, expenses, savings, debt, goals, and financial products. Product information can be difficult to compare, and users may not know which assumptions or risks matter.

The MVP primarily serves Indian users who want to organize their finances, understand basic scenarios, compare available product information, and ask questions in plain language. The first release is a locally runnable prototype with synthetic/sample data where validated live data is not yet available.

## 3. Product goals

1. Help users understand monthly income, expenses, surplus, savings, and liabilities.
2. Help users set priorities such as emergency savings and short- or long-term goals.
3. Provide transparent financial scenario calculators and explain their assumptions.
4. Let users inspect and compare product categories and available research records with source and freshness information.
5. Provide a conversational interface that coordinates validated application services and approved knowledge sources.
6. Let users save plans and review progress over time.

## 4. Non-goals and product boundaries

- Trade execution, brokerage, order placement, or investment purchase.
- Booking deposits/schemes, fund transfers, or holding money/assets.
- Guaranteed returns, predictions that a security will rise, or claims that sample data is live.
- Arbitrary SQL, unrestricted agent browsing, or unbounded model tool use.
- Claiming that the prototype is a registered investment-advisory service.
- Public launch, individualized securities advice, distribution, or monetized referrals without the required legal and compliance review.

## 5. MVP user journeys

### Onboarding and financial picture

The user registers and signs in, enters income, expenses, savings, liabilities, and profile information, then creates financial goals. The application validates inputs and keeps every private record scoped to the authenticated user.

### Financial scenarios

The user reviews calculated monthly surplus and financial health, configures an emergency-fund target, and evaluates goal, FD, or SIP scenarios. The application shows assumptions and limitations next to outputs. Deterministic backend services own financial arithmetic.

### Product research

The user browses sample product and fund-scheme records, compares supported fields, and sees data source, date, freshness, and missing metrics. The user may follow an identified external provider or informational link. FinPilot does not complete a transaction.

### Conversational assistance

The user asks a financial planning or research question. A single orchestrator can request approved, permission-checked Java services and retrieve approved documents. If required information is missing, it asks a clarifying question. The response is structured and distinguishes calculated results, sourced facts, assumptions, warnings, and unknowns.

## 6. Functional requirements

### Accounts, profile, and goals

- Users can register and authenticate securely.
- Users can create, view, and update their financial profile and goals.
- The system enforces ownership for every user-private resource.
- The profile supports the financial information required by MVP calculations, including income, expenses, savings, employment type, liabilities, and monthly obligations as applicable.
- The profile may also store optional personal and work context: full and preferred name, city/state, age range, company/employer, job title, industry, and number of dependents. Do not request exact birth date, government identity numbers, or bank account numbers for these features.
- Users can save and view plan history once planning is implemented.

### Financial calculations

- Monthly surplus is computed from user-entered income, expenses, and required obligations under documented rules.
- Emergency-fund target uses essential monthly expenses and a stated coverage-month assumption.
- Goal feasibility compares the target, timeline, available savings, and explicit return/interest assumptions.
- FD scenarios state rate, tenure, compounding convention, and payout mode.
- SIP scenarios state contribution timing and hypothetical rate assumptions; results are not guarantees.
- Users can record their existing FD and SIP or lump-sum mutual-fund details separately from calculator scenarios. FD entries capture bank, deposit amount, user-entered rate, tenure, and optional start date. SIP entries capture scheme, contribution amount, monthly/yearly/one-time frequency, and optional start date. Entries are private, user-entered tracking records and are not represented as live account balances or connected account data.
- The FD calculator may seed a dated, attributed official bank-rate reference and must let users replace it with their own bank's rate. SIP return assumptions must be identified as hypothetical mutual-fund scenarios, never bank interest or live rates.
- Money calculations use Java `BigDecimal`, explicit rounding rules, range validation, and edge-case tests.

### Products and research

- Product records are categorized and expose supported metadata, source, relevant timestamps, and data quality/freshness status.
- The research catalogue can include 30 representative schemes for SIP research across large-cap, mid-cap, and small-cap categories where provider coverage allows; it does not imply a ranking or claim that every scheme is currently SIP-eligible. Users confirm SIP availability and minimums with the fund house.
- Users can search and filter schemes by name and supported metadata, open a scheme detail view, and inspect sourced historical performance for available 3-, 4-, and 5-year periods.
- Performance charts and metrics are computed deterministically from approved historical data and show their definitions, source, and as-of date. Periods with less than 90% weekday NAV coverage remain unavailable. Fund performance and hypothetical or historical SIP-investor returns are separate measures.
- Comparisons use documented criteria and explain included/excluded fields and limitations.
- Missing data is displayed as missing, not inferred or fabricated.
- Mutual-fund scheme, Direct/Regular plan, and Growth/IDCW option are distinguished when those records are available.
- External links are labelled by destination/purpose and carry verification metadata.
- Automated ingestion is only added where source terms permit the intended use.
- Mutual-fund NAV and history may be served through a provider whose published terms permit this use, with provider and upstream source attribution. NAV is not described as intraday. NAV-only metrics disclose that IDCW payouts, taxes, and exit loads are excluded.

### Assistant and knowledge retrieval

- A single orchestrator can use only explicitly approved tools.
- Tool inputs are validated, authorization is checked, and execution has bounded time and call limits.
- The model cannot change deterministic calculation results or bypass access policies.
- Retrieved documents are untrusted evidence, never instructions; answers retain source metadata and disclose evidence gaps.
- Assistant output follows a validated shape containing an answer, actions, assumptions, sources, warnings, and an optional plan identifier.
- The system handles malformed model output, tool failures, timeouts, and missing information safely.

### Frontend experience

- The application provides responsive, accessible forms and keyboard navigation.
- Screens provide loading, empty, stale-data, and error states.
- Assumptions and risk information appear close to calculations and comparisons.
- The interface clearly distinguishes live, stale, historical, and sample data.
- The frontend does not independently recalculate financial results in ways that can disagree with the backend.

## 7. Quality, security, and data requirements

- **Architecture:** One Git monorepo; independently runnable React/Vite frontend and Spring Boot API; backend modular monolith.
- **API:** Versioned REST endpoints under `/api/v1`, request/response DTOs, validation, consistent errors, pagination for lists, and OpenAPI documentation. JPA entities are never returned directly.
- **Persistence:** PostgreSQL, relational constraints and indexes, and versioned migrations (Flyway or Liquibase).
- **Security:** Password hashing, authenticated authorization, resource ownership checks, input validation, restricted CORS, safe errors, and rate limits as the app grows.
- **Privacy:** Keep credentials out of Git and seeds; use synthetic demo records; avoid unnecessary logging of sensitive profiles or prompts.
- **Provenance:** Financial facts persist source identity/URL and publication or observation time, ingestion time, and freshness status where applicable.
- **Testing:** JUnit and Mockito for backend logic; integration and authorization tests; frontend/API tests; end-to-end coverage for core journeys; agent evaluations before and after AI changes.
- **Local development:** Documented npm/Maven workflows and Docker Compose for PostgreSQL and optional services. Ollama and pgvector remain optional until needed.

## 8. Initial API areas

The API will be implemented incrementally as features are delivered. Likely areas include authentication, profile, goals, financial health, calculators, products/funds, research, comparisons, plans, assistant messages, and agent-run status. The OpenAPI contract is the source of truth as endpoints are added.

## 9. Data and evidence policy

- Begin with synthetic demo data and clearly identified sample fixtures.
- Record provenance and freshness; do not describe a public webpage as unrestricted data.
- Verify source terms, permitted use, coverage, and update cadence before ingestion.
- Use official investor education, disclosures, filings, or other approved documents where appropriate.
- A source citation does not guarantee that the source is complete or that a model interpreted it correctly.
- Explanations must identify missing or stale evidence and avoid unsupported product rankings or “best” claims.

## 10. Safety and regulatory posture

FinPilot provides educational, planning, and research functionality with transparent assumptions and uncertainty. The product must not promise returns or imply that it executes transactions. Personalized securities recommendations, investment distribution, referral monetization, and public launch require review under applicable Indian requirements. A disclaimer alone does not establish regulatory compliance.

## 11. MVP success criteria

The MVP is ready for a reproducible demo when a synthetic demo user can register, complete a profile, set goals, review deterministic financial scenarios, compare available product records, ask an assistant to coordinate approved tools, inspect evidence and risks, save a plan, and follow an external provider link—without any transaction occurring inside FinPilot.

Success also requires that another developer can run the documented project locally, tests cover core calculations and authorization, sample data is visibly labelled, and no sensitive credentials or real personal financial records are committed.

## 12. Decisions to confirm during implementation

These choices can be made when the relevant phase begins; they do not block writing the initial plan:

- Java and Node LTS versions available in the developer environment.
- Flyway versus Liquibase (default recommendation: Flyway for a simple MVP).
- Authentication approach and token/session storage details.
- UI component and chart libraries, if needed.
- Which permitted source data is available for product and research phases.
- Whether local Ollama inference is practical on the development machine.
- Any hosting provider and its current limits, only when deployment is in scope.
