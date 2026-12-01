# Job-Match Tracker (live)

[![ci](https://github.com/Otheneus/job-match-live/actions/workflows/ci.yml/badge.svg)](https://github.com/Otheneus/job-match-live/actions/workflows/ci.yml)

**Live:** https://job-match-live.onrender.com — free to use, sign up with an e-mail and a password.

Paste a job posting and your CV. An LLM (Claude, via the Anthropic API) pulls out the job's
requirements, checks each one against the CV, scores the fit from 0 to 100, lists the missing
skills and suggests concrete CV edits. Then track the application itself: company, role, link,
notes, the linked analysis, and its status (APPLIED → TEST → INTERVIEW → OFFER / REJECTED) with
a full status history.

This is the production version of [ai-job-match-tracker](https://github.com/Otheneus/ai-job-match-tracker):
same matching engine, plus what it takes to put it in front of real users:
**accounts with per-user data, rate limits that cap LLM spend, product analytics, error tracking,
an in-app feedback form, and a public deploy.**

**Stack:** Java 21, Spring Boot 4, Spring Security (JWT), Spring Data JPA, PostgreSQL 17, Flyway,
Anthropic Java SDK, Sentry, React 19 + Vite, JUnit 5, Testcontainers, Docker, GitHub Actions,
Render + Neon.

> CV line: **Job-Match Tracker — Java, Spring Boot, React, LLM API:** shipped an LLM-powered
> CV/job-match app to _N_ users (_M_ analyses run); added sign-in, per-user rate limits,
> analytics and error tracking, and shipped _K_ improvements from user feedback.
> _(Numbers come from the admin page; fill them in only from real usage.)_

## Users & feedback

_Filled in from the live admin page (`Admin` tab). Do not edit by hand without real data._

| Metric | Value | As of |
|---|---|---|
| Registered users | _TBD_ | _date_ |
| Weekly active users (peak) | _TBD_ | _date_ |
| Analyses run | _TBD_ | _date_ |
| Feedback messages | _TBD_ | _date_ |
| Average rating (1–5) | _TBD_ | _date_ |

### Improvements shipped from feedback

| # | What users said | What I changed | Shipped |
|---|---|---|---|
| 1 | _TBD_ | _TBD_ | _date / commit_ |
| 2 | _TBD_ | _TBD_ | _date / commit_ |
| 3 | _TBD_ | _TBD_ | _date / commit_ |

## What makes it production-ready

| Concern | How |
|---|---|
| **Sign-in** | E-mail + password (BCrypt), stateless HS256 JWT (30 days) sent as a Bearer token. Every analysis and application row has a `user_id`; every query filters by it, so another user's id returns 404, not their data. Users can delete their account and all their data (`DELETE /api/me`). |
| **LLM key stays server-side** | `ANTHROPIC_API_KEY` is only an env var on the server. The browser never sees it; it only calls our API. No key = offline demo mode (deterministic keyword matcher), so the deploy works for free. |
| **Spend limits** | Per user: 10 analyses per rolling 24 h and 3 per minute. Global: 150 analyses per 24 h across all users, the hard ceiling on spend (~$15/day worst case on Opus 5.5). Counted from database events, so restarts do not reset them; failed LLM calls count too. Sign-ups (5/h) and failed log-ins (20/h) are throttled per IP. All configurable by env var. Over the limit → `429` with `reason: RATE_LIMITED`, and the UI shows the remaining quota. |
| **Analytics** | Self-hosted `app_event` table: `SIGNUP`, `LOGIN`, `VISIT` (first page load per user per day), `ANALYSIS_REQUESTED`, `ANALYSIS_FAILED`, `RATE_LIMITED`, `APPLICATION_CREATED`, `STATUS_CHANGED`, `FEEDBACK`, `SERVER_ERROR`, `CLIENT_ERROR`. The **Admin** tab (accounts listed in `ADMIN_EMAILS`) shows 24 h / 7 d / 30 d counts, daily/weekly/monthly active users and 30-day daily charts. No third-party tracking, no cookies. |
| **Error tracking** | Every unexpected server error becomes a `500` ProblemDetail, is logged, and is counted as a `SERVER_ERROR` event; uncaught browser errors are posted to `/api/client-errors`. Both are listed on the Admin tab. Setting `SENTRY_DSN` also sends server and browser errors (with stack traces) to Sentry; without it nothing leaves the server. |
| **Feedback** | `Feedback` tab: optional 1–5 rating + message, tagged with the tab the user came from. Stored in the `feedback` table, listed on the Admin tab. |
| **Health / ops** | `/actuator/health` (used by Render), Flyway migrations on start-up, small DB pool for free Postgres tiers, non-root Docker user. |

## How it works

```
React (Vite) ──Bearer JWT──▶ Spring Security ──▶ REST controllers ──JPA──▶ PostgreSQL (Flyway)
                                                     │        │
                                         AnalysisLimits      EventService ──▶ app_event (analytics + limits)
                                                     │
                                                     ▼
                                           LlmProvider (interface)
                                            ├─ AnthropicLlmProvider → Claude Messages API, structured JSON output
                                            └─ FakeLlmProvider      → deterministic keyword matcher (tests / no key)
                                                     │
                                                     ▼
                                MatchResultParser (validate) → ScoreCalculator → analysis table
```

1. `POST /api/analyses` checks the user's and the global limits, records `ANALYSIS_REQUESTED`,
   then sends the posting and CV to the active `LlmProvider`.
2. `AnthropicLlmProvider` calls Claude (`claude-opus-5-5` by default) with a **JSON schema**
   (`output_config.format`), so the answer has a fixed shape: requirements (MUST / NICE, matched,
   evidence), score, missing skills, suggestions, summary.
3. `MatchResultParser` does not trust the answer: it rejects bad JSON, out-of-range scores and
   empty requirement lists, drops duplicates and adds every unmatched MUST requirement to the
   missing skills. Refusals, cut-off answers and API errors become a `502` with `reason: LLM_ERROR`.
4. `ScoreCalculator`: **70 % weighted requirement coverage** (MUST = 2, NICE = 1, computed in code)
   **+ 30 % the model's own score**.
5. The validated result is stored as JSON next to the score columns, owned by the user.

## Deploy (Render + Neon, both free)

1. **Database:** create a free project at [neon.tech](https://neon.tech). From *Connection details*,
   note the **direct** host (not the `-pooler` one), database name, user and password.
2. **App:** in Render, *New → Blueprint*, paste this repo's URL. Render reads [`render.yaml`](render.yaml)
   and asks for the `sync: false` values:
   - `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` from Neon (`DB_SSLMODE=require` is preset)
   - `ADMIN_EMAILS`: the e-mail you will sign up with, to get the Admin tab
   - `ANTHROPIC_API_KEY`: leave empty for demo mode, or paste a key to use Claude
     (also set a monthly spend limit in the Anthropic Console)
   - `SENTRY_DSN`: optional
   `JWT_SECRET` is generated by Render.
3. Wait for the Docker build and the health check, open the `onrender.com` URL, sign up with the
   admin e-mail. Flyway creates the schema on first start.
4. Updates: a Blueprint created from a public URL does not auto-deploy. Use *Manual Deploy* in
   Render, or connect the GitHub repo to deploy on every push.

The free Render instance sleeps after 15 minutes without traffic; the first request after that
takes about a minute. Neon's free compute also suspends when idle and wakes in about a second.

## Run it locally

```bash
docker compose up --build
# http://localhost:8080 (UI), http://localhost:8080/swagger-ui.html (API docs)
```

Sign up in the UI. To see the Admin tab locally: `ADMIN_EMAILS=you@example.com docker compose up --build`.
To use Claude instead of the offline matcher, also export `ANTHROPIC_API_KEY`.

Local dev without Docker for the app:

```bash
docker compose up -d db                    # PostgreSQL on :5432
mvn spring-boot:run                        # API on :8080 (JDK 21 + Maven)
cd frontend && npm install && npm run dev  # UI on :5173, proxies /api to :8080
```

### Configuration

| Env var | Default | What |
|---|---|---|
| `JWT_SECRET` | dev-only value | HS256 signing key, ≥ 32 bytes. **Set it in production.** |
| `JWT_TTL` | `30d` | Token lifetime |
| `ADMIN_EMAILS` | *(empty)* | Comma-separated e-mails that see the Admin tab |
| `ANTHROPIC_API_KEY` | *(empty)* | Claude API key. Empty = offline fake provider |
| `LLM_PROVIDER` | `auto` | `auto`, `anthropic` or `fake` |
| `LLM_MODEL` | `claude-opus-5-5` | Claude model id |
| `LLM_MAX_TOKENS` | `16000` | Output cap per analysis |
| `LIMIT_USER_DAILY` | `10` | Analyses per user per rolling 24 h (0 = off) |
| `LIMIT_USER_PER_MINUTE` | `3` | Analyses per user per minute |
| `LIMIT_GLOBAL_DAILY` | `150` | Analyses for all users together per 24 h: the spend ceiling |
| `LIMIT_SIGNUPS_PER_IP` | `5` | Sign-ups per IP per hour |
| `LIMIT_FAILED_LOGINS_PER_IP` | `20` | Failed log-ins per IP per hour |
| `SENTRY_DSN` / `SENTRY_ENVIRONMENT` | *(empty)* / `production` | Sentry error tracking (optional) |
| `DB_HOST` / `DB_PORT` / `DB_NAME` / `DB_USER` / `DB_PASSWORD` | `localhost` / `5432` / `jobmatch` / `jobmatch` / `jobmatch` | PostgreSQL |
| `DB_SSLMODE` / `DB_POOL_SIZE` | `prefer` / `5` | `require` for Neon; connection pool size |

## API

All errors are RFC 9457 `ProblemDetail` JSON with a `reason` field for app errors.
Interactive docs: `/swagger-ui.html` (click *Authorize* and paste a token), spec: `/v3/api-docs`.

| Method | Path | What |
|---|---|---|
| `POST` | `/api/auth/signup` | `{email, password}` → `{token, user}` (201; 409 `EMAIL_TAKEN`) |
| `POST` | `/api/auth/login` | `{email, password}` → `{token, user}` (401 `BAD_CREDENTIALS`) |
| `GET` | `/api/me` | Me + `analysesLeftToday` / `dailyLimit`; records the daily visit |
| `DELETE` | `/api/me` | Delete my account and all my data |
| `POST` | `/api/analyses` | Analyse `{jobText, cvText}` (201; 429 `RATE_LIMITED`) |
| `GET` | `/api/analyses` · `/api/analyses/{id}` | My analyses / one with full result |
| `DELETE` | `/api/analyses/{id}` | Delete (linked applications are kept, just unlinked) |
| `POST` | `/api/applications` | Create `{company, role, link?, notes?, analysisId?, status?}` |
| `GET` | `/api/applications?status=…` · `/api/applications/stats` · `/api/applications/{id}` | List, counts per status, one with history |
| `PUT` | `/api/applications/{id}` | Update details |
| `PATCH` | `/api/applications/{id}/status` | Move to `{status, note?}` (409 if unchanged) |
| `DELETE` | `/api/applications/{id}` | Delete |
| `POST` | `/api/feedback` | `{rating?, message, page?}` |
| `POST` | `/api/client-errors` | `{message}` from the browser's error handler |
| `GET` | `/api/admin/stats` · `/api/admin/feedback` | Admins only (403 `NOT_ADMIN`) |
| `GET` | `/api/llm` · `/api/config` | Public: active LLM, Sentry DSN for the browser |

## Tests

`mvn verify` runs 43 tests (Docker needed for Testcontainers), no API key needed:

- **API tests** over real HTTP against PostgreSQL in Testcontainers, each test with its own fresh
  user: auth (sign-up, log-in, wrong password, duplicates, weak passwords, 401 without a token),
  **data isolation** (a second user gets 404 for the first user's analyses and applications and
  cannot link them), account deletion, **rate limits** (per-user then global cap, failed-login
  throttle), feedback, admin stats and 403 for non-admins, plus the original analysis and
  application flows.
- **LLM over HTTP** (`AnthropicLlmProviderTest`): the real Anthropic SDK client against an OkHttp
  `MockWebServer` that plays the Messages API.
- **Unit tests**: `MatchResultParserTest`, `ScoreCalculatorTest`, `FakeLlmProviderTest`.

CI (GitHub Actions) runs the tests, the frontend build and the Docker build on every push.

## Project layout

```
src/main/java/com/jobmatch/
  auth/         sign-up / log-in, JWT, /api/me, per-IP throttle
  user/         AppUser entity
  analysis/     Analysis entity, service, controller, AnalysisLimits (rate limits)
  application/  JobApplication + StatusChange, service, controller
  events/       app_event analytics (EventService, EventRepository)
  feedback/     feedback form API
  admin/        admin stats + feedback list
  llm/          LlmProvider, Anthropic + fake providers, parser, scorer
  common/       ProblemDetail errors, ErrorReporter (Sentry + counters)
  config/       Security (JWT), OpenAPI, properties
src/main/resources/db/migration/   Flyway SQL (V2 = users, events, feedback)
frontend/       React + Vite UI (built into the jar's /static by the Dockerfile)
render.yaml     Render Blueprint
```

## Built AI-first

I planned and steered this project, and the code, tests, Docker setup, CI and this README were
written with AI coding tools, mainly [Claude Code](https://claude.com/claude-code). My part: the
product idea, the requirements, the design choices (provider interface with a deterministic fake,
code-computed coverage score, strict validation of model output, database-backed spend limits,
self-hosted analytics instead of a third-party tracker), reviewing the code, running the tests
and the app, deploying it, and talking to the users.

## Limits

- No password reset or e-mail verification yet. Lost password = new account.
- CV input is plain text (no PDF upload yet).
- The per-IP throttle is in memory, so it resets when the free instance restarts; the LLM spend
  limits are in the database and do not.
- The fake provider only knows a fixed skill list; it is a demo / test double.
