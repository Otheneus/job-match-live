# Job-Match Tracker (live)

[![ci](https://github.com/Otheneus/job-match-live/actions/workflows/ci.yml/badge.svg)](https://github.com/Otheneus/job-match-live/actions/workflows/ci.yml)

**Live:** https://job-match-live.onrender.com — sign up with any e-mail and a password.

> **How the matching works:** the live site uses Claude (`claude-opus-5-5`) through the Anthropic
> API, capped at 20 analyses a day across all users. Without an API key configured, the app
> falls back to a built-in keyword matcher and shows an "offline demo mode" badge and banner.
> It runs on free hosting: if nobody has used it for 15 minutes the server is asleep, and the
> first visit takes about a minute while it starts (measured ~1 min to first page at Render's
> free-tier CPU limit, plus Render's own container start).

Paste a job posting and your CV. With an API key configured, an LLM (Claude, via the Anthropic
API) pulls out the job's requirements, checks each one against the CV, scores the fit from 0 to
100, lists the missing skills and suggests concrete CV edits. Then track the application itself:
company, role, link, notes, the linked analysis, and its status
(APPLIED → TEST → INTERVIEW → OFFER / REJECTED) with a full status history.

| Sign-up page (no key set: demo banner) | An analysis (keyword matcher, no key set) |
|---|---|
| ![Sign-up page with the demo-mode banner](docs/sign-up.jpg) | ![Analysis result: score, requirements with evidence, missing skills](docs/analysis.jpg) |

This is the production version of [ai-job-match-tracker](https://github.com/Otheneus/ai-job-match-tracker):
same matching engine, plus what it takes to put it in front of real users:
**accounts with per-user data, rate limits that cap LLM spend, product analytics, error tracking,
an in-app feedback form, and a public deploy.**

**Stack:** Java 21, Spring Boot 4, Spring Security (JWT), Spring Data JPA, PostgreSQL 17, Flyway,
Anthropic Java SDK, React 19 + Vite, JUnit 5, Testcontainers, Docker, GitHub Actions,
Render + Neon. Optional: Sentry (supported, not switched on for the live site).

## What makes it production-ready

| Concern | How |
|---|---|
| **Sign-in** | E-mail + password (BCrypt), stateless HS256 JWT (30 days) sent as a Bearer token. Every analysis and application row has a `user_id`; every query filters by it, so another user's id returns 404, not their data. Users can delete their account and all their data (`DELETE /api/me`). |
| **LLM key stays server-side** | `ANTHROPIC_API_KEY` is only an env var on the server. The browser never sees it; it only calls our API. No key = offline demo mode (deterministic keyword matcher), so the deploy works for free. |
| **Spend limits** | Per user: 10 analyses per rolling 24 h and 3 per minute. Global: 20 analyses per 24 h across all users on the live site (`LIMIT_GLOBAL_DAILY`, default 150), the hard ceiling on spend. Worst case on Claude Opus 5.5 ($4 / $20 per million input / output tokens): ~15k input + 16k output tokens per analysis ≈ $0.38, so ≈ $8 per day if the global cap is used up by maximum-size requests; a typical analysis costs a few cents. `max_tokens` is 16,000 and inputs are capped at 20,000 characters each. Counted from database events, so restarts do not reset them; failed LLM calls count too. Sign-ups (5/h) and failed log-ins (20/h) are throttled per IP. All configurable by env var. Over the limit → `429` with `reason: RATE_LIMITED`, and the UI shows the remaining quota. |
| **Analytics** | Self-hosted `app_event` table: `SIGNUP`, `LOGIN`, `VISIT` (first page load per user per day), `ANALYSIS_REQUESTED`, `ANALYSIS_FAILED`, `RATE_LIMITED`, `APPLICATION_CREATED`, `STATUS_CHANGED`, `FEEDBACK`, `SERVER_ERROR`, `CLIENT_ERROR`. The **Admin** tab (accounts listed in `ADMIN_EMAILS`) shows 24 h / 7 d / 30 d counts, daily/weekly/monthly active users and 30-day daily charts. No third-party tracking, no cookies. |
| **Error tracking** | Every unexpected server error becomes a `500` ProblemDetail, is logged, and is counted as a `SERVER_ERROR` event; uncaught browser errors are posted to `/api/client-errors`. Both are listed on the Admin tab. Setting `SENTRY_DSN` also sends server and browser errors (with stack traces) to Sentry; without it nothing leaves the server. |
| **Feedback** | `Feedback` tab: optional 1–5 rating + message, tagged with the tab the user came from. Stored in the `feedback` table, listed on the Admin tab. |
| **Cold start on free hosting** | Render's free instance has 0.1 CPU, so a plain `java -jar` took **~190 s** to serve its first page (measured locally with `--cpus=0.1 --memory=512m`). The Docker image now records a class-data-sharing (CDS) archive at build time, starts with the C1-only JIT and the serial GC, and creates most Spring beans lazily (Flyway, Hibernate and error reporting still start eagerly, so a bad schema fails the deploy): **~47 s** under the same limits. See [Cold start](#cold-start). |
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
4. **Deploys from CI:** Render's own auto-deploy is off (`autoDeployTrigger: 'off'`), so each push
   is deployed once, by CI, and only after the tests pass. Set it up once:
   - Render → the `job-match-live` service → **Settings** → **Deploy Hook** → copy the URL.
   - GitHub → the repo → **Settings** → **Secrets and variables** → **Actions** →
     **New repository secret**, name `RENDER_DEPLOY_HOOK_URL`, paste the URL.

   On a push to `main`, the `deploy` job in [`ci.yml`](.github/workflows/ci.yml) waits for `test`,
   `frontend` and `docker`, calls the hook with `ref=<commit>` so Render builds exactly the commit
   that passed, then polls `/api/config` until it reports that commit (from Render's
   `RENDER_GIT_COMMIT`) and checks `/actuator/health` and `/api/llm`. It fails if the new version is
   not live within 25 minutes. Without the secret the job is skipped with a notice; it never runs
   for pull requests. *Manual Deploy* in Render still works.

### Turn on Claude for your deploy

To switch a deploy from the keyword matcher to Claude (no code change needed):

1. In the [Anthropic Console](https://console.anthropic.com), set a **monthly spend limit** first
   (Settings → Limits). The provided `render.yaml` allows at most 20 analyses a day (`LIMIT_GLOBAL_DAILY` in
   `render.yaml`, ≈ $8/day worst case); change it there and in Render to move the ceiling.
2. Create an API key there.
3. In Render, open the `job-match-live` service → **Environment**, paste it as `ANTHROPIC_API_KEY`
   and save. Render redeploys, and the badge in the app changes from "offline demo mode" to
   `anthropic · claude-opus-5-5`.

The key is only ever an environment variable on the server; the browser never sees it.

### Cold start

The free Render instance sleeps after 15 minutes without traffic. The next visitor first waits
for Render to start the container, then for the JVM and Spring. Measured locally with the
same CPU and memory limits as Render's free instance:

| | Plain `java -jar` (before) | CDS + JVM flags + lazy init (now) |
|---|---|---|
| Local, `--cpus=0.1 --memory=512m`, time to first page | 192 s | 47 s |

After that, the first sign-up takes a few seconds more (BCrypt on 0.1 CPU); warm requests take well under a second.

Neon's free database also suspends when idle and adds its own short wake-up to the first database
request; the JVM start was the main cost.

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
| `LIMIT_GLOBAL_DAILY` | `150` | Analyses for all users together per 24 h: the spend ceiling (`20` on the live site, set in `render.yaml`) |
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

`mvn verify` runs 45 tests (Docker needed for Testcontainers), no API key needed:

- **API tests** over real HTTP against PostgreSQL in Testcontainers, each test with its own fresh
  user: auth (sign-up, log-in, wrong password, duplicates, weak passwords, 401 without a token),
  **data isolation** (a second user gets 404 for the first user's analyses and applications and
  cannot link them), account deletion, **rate limits** (per-user then global cap, failed-login
  throttle), feedback, admin stats and 403 for non-admins, plus the original analysis and
  application flows.
- **LLM over HTTP** (`AnthropicLlmProviderTest`): the real Anthropic SDK client against an OkHttp
  `MockWebServer` that plays the Messages API.
- **Spend protection** (`SpendProtectionApiTest`): the real client against an API that refuses the
  request: a clear `502 LLM_ERROR`, the failed call still uses quota, and the per-minute limit blocks
  the next call before it reaches Claude.
- **Unit tests**: `MatchResultParserTest` (validation, near-duplicate missing skills), `ScoreCalculatorTest`, `FakeLlmProviderTest`.

CI (GitHub Actions) runs the tests, the frontend build and the Docker build on every push; on `main` a
fourth job deploys the commit to Render once the deploy-hook secret is set (see Deploy).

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
and the app, and deploying it.

## Limits

- Without an API key the site runs the offline keyword matcher, which only knows a fixed skill list.
- No password reset or e-mail verification yet. Lost password = new account.
- CV input is plain text (no PDF upload yet).
- The per-IP throttle is in memory, so it resets when the free instance restarts; the LLM spend
  limits are in the database and do not.
