# Onboarding: статусы адаптации нового сотрудника

## Product

We build an internal onboarding tool. People track **onboardings** (one per new hire).

## Who takes part

Only two roles sign in. The others are people **on the record**, so everyone knows who to ask.

| Person | Signs in? | What they do |
| --- | --- | --- |
| **Manager** | yes, role `MANAGER` | creates the onboarding, names the mentor and the IT contact, starts it on the first day |
| **HR** | yes, role `HR` | checks documents and access, gives the final sign-off — the only role that completes |
| **New hire** | no | the person the record is about: name, position, department, first day |
| **Mentor** | no | meets the new hire on day one and owns the first weeks |
| **IT** | no | prepares laptop and accounts; the server calls the IT access service when HR completes (see Downstream) |

The web page shows a checklist for each stage (before day one → first weeks → sign-off). It is derived from the status and the people on the record; it is not a separate table and has no endpoint.

## Core item

An onboarding has a surrogate `OnboardingId` (UUID), a human business key (`OB-7`), a title, an `OnboardingStatus` and `OnboardingPeople` (new hire, position, department, start date, mentor, IT contact — all optional, set once at create).

- `OnboardingId` — UUID, `parse` rejects null and blank.
- `OnboardingStatus` — sealed: `Planned`, `Started`, `Done`.
- `OnboardingPolicy` — `move(from, to)` returns the new status or throws `IllegalStateException`.

## Status table

| # | From | To | Result | Reason |
| --- | --- | --- | --- | --- |
| 1 | Planned | Started | allowed | the new hire's first day came |
| 2 | Started | Done | allowed | the checklist is complete and HR signed off |
| 3 | Planned | Done | forbidden | skipped the whole checklist |
| 4 | Done | Planned | forbidden | reopen after HR sign-off |

## Forbidden — why

- **Planned → Done.** The hire would count as onboarded without any training or access setup. `NotStartedCannotFinish` stops it.
- **Done → Planned.** HR already signed off. Reopening needs a new onboarding, not a status reset.

## Architecture

**One modular monolith**: one Spring Boot program, one PostgreSQL database, one deploy. Two Maven modules:

| Module | What | Depends on |
| --- | --- | --- |
| `onboarding-domain` | `OnboardingId`, sealed `OnboardingStatus`, `OnboardingPolicy`, `Rule` (`TransitionRule`, `NotStartedCannotFinish`, `ChainRule`), the `CompletionNotifier` port, domain exceptions | JDK only. Compiles without `spring-web`, no Spring at all |
| `onboarding-app` | Spring Boot 3.4: REST, security, JPA + Flyway, RestClient, the page | `onboarding-domain` |

Packages inside `onboarding-app` (arrows point inward, to `domain`):

```
  dto        request / response records, ApiError, OnboardingCompletedEvent (outbound payload)
  handler    OnboardingController, AuthController, MeController, ApiExceptionHandler, CorrelationFilter
  client     HttpCompletionNotifier (RestClient), DownstreamProperties
  config     Application, RuleConfig (@Bean Rule chain), OnboardingService (@Service, injects Rule)
  security   SecurityConfig (filter chain, JWT, dev users), TokenService, JsonSecurityErrors
  persistence OnboardingEntity (@Entity), OnboardingJpa (EntityManager), OnboardingMapper
                         \        |        /
                      onboarding-domain (no org.springframework, jakarta.*, java.sql, java.net.http)
```

**External systems**

- PostgreSQL 16 — the only database (Flyway owns the schema).
- IT access service — receives one `POST /api/v1/onboarding-events` when an onboarding is DONE (see Downstream).
- The browser page — served by the same process at `/`.

**What could become a service later.** The notification to the IT access service (`client` + `CompletionNotifier`) is the seam: it already talks HTTP through a port and carries the correlation id. Identity (login and users) is the second candidate once real accounts arrive. Neither is split now: a second service means a second deploy, a second database and network failures between them, for a team of two and one item type.

## Schema

Flyway owns the schema: `onboarding-app/src/main/resources/db/migration/V1__create_onboarding.sql` runs on startup, then Hibernate checks the entity against it (`ddl-auto: validate`). Hibernate never creates or alters tables.

- `onboarding.status` CHECK lists `PLANNED`, `STARTED`, `DONE` — the same tokens as `OnboardingStatus` and the status table above.
- A schema change is a new file. `V2__onboarding_people.sql` adds the optional people columns (`new_hire_name`, `position`, `department`, `start_date`, `mentor`, `it_contact`); V1 was not touched, old rows keep NULLs.
- Tests `DELETE FROM onboarding`; they never drop the table.

Reset a local database that was created by hand (connect to `postgres`, not `css`):

```
DROP DATABASE IF EXISTS css WITH (FORCE);
CREATE DATABASE css OWNER css;
```

## Who may do what (Lab 5)

Two roles. Onboarding is run by a **MANAGER** (the new hire's manager) and signed off by **HR**. The locked action is **complete** (`STARTED → DONE`): only HR may finish an onboarding.

| Action | MANAGER | HR | No token |
| --- | --- | --- | --- |
| `POST /api/v1/auth/login` | anyone | anyone | allowed |
| Create and read an onboarding (`POST /api/v1/onboardings`, `GET /api/v1/onboardings/{id}`) | yes | yes | 401 |
| Start (`POST /api/v1/onboardings/{id}/start`, `PLANNED → STARTED`) | yes | yes | 401 |
| **Complete** (`POST /api/v1/onboardings/{id}/complete`, `STARTED → DONE`) | **403** | yes | 401 |
| `GET /api/me` | yes | yes | 401 |
| `GET /actuator/health`, `GET /actuator/info` | anyone | anyone | allowed |
| The auth page (`/`, `/index.html`, `/app.css`, `/app.js`, `/favicon.svg`) | anyone | anyone | allowed |
| springdoc UI and `/v3/api-docs/**` | anyone | anyone | allowed |
| `/actuator/**` other than health and info | 404 | 404 | 404 (not exposed, does not exist) |
| Anything else | 403 | 403 | 401 |

- 401 means "I don't know you": no token, not a JWT, wrong signature, expired, or `iss` is not `onboarding`. Body: `UNAUTHENTICATED`, `valid token required`.
- 403 means "I know you, and the answer is no". Body: `FORBIDDEN`, `not allowed for your role`. The row does not change.
- HR completing an onboarding that was never started is `409 TRANSITION_NOT_ALLOWED`: the policy still decides.
- The actor in the log is `Authentication.getName()` (the token's `sub`), never a JSON field.

### Login and token

`POST /api/v1/auth/login {"username","password"}` → `{"accessToken","tokenType":"Bearer","expiresIn":900}`.

- Token: HS256, `iss` = `onboarding`, `sub` = username, `iat`, `exp` (15 minutes), `roles` = `["HR"]` (no `ROLE_` prefix in the token; the converter adds it).
- Unknown user and wrong password are the same `401 UNAUTHENTICATED`, `bad username or password`.
- Dev users (`dev` profile only, BCrypt hashes in memory): `aliya` / `manager-dev` (MANAGER), `nurlan` / `hr-dev` (HR). Prod ships none.
- Secret: `app.jwt.secret` in `application-dev.yaml` (classroom value), `CSS_JWT_SECRET` in prod. Shorter than 32 bytes fails at startup. No secret in `src/main/java`.

### Web app

`http://localhost:8080/`, plain JS served from `onboarding-app/src/main/resources/static/` by the same process (no CORS, one deploy).

- **Sign-in screen** — the role comes from `GET /api/me`; demo accounts fill the form in the dev profile.
- **Dashboard** — counts by status, who starts soon, your next steps (HR sees what waits for sign-off).
- **Onboardings** — table with filters; a row opens the detail panel: status steps, team, checklist, Start / Complete. A MANAGER pressing Complete gets the server's 403 and the page reads the row again to show it did not change.
- **New onboarding** — new hire, team, record; the title fills itself from name and position; server errors mark the field.
- **People & roles**, **Activity** (every request with its correlation id).

The token lives in a JavaScript variable only: not in the URL, not in `localStorage`, not on the page; 401 sends you back to sign-in. The API has no list endpoint on purpose, so the device keeps only the **ids** it created or opened (`localStorage["onb.ids"]`) and reads each one again after sign-in; a 404 drops it.

## REST API (v1)

| Call | Result |
| --- | --- |
| `POST /api/v1/onboardings` `{"businessKey":"OB-7","title":"New hire Alex"}` + `Authorization: Bearer …` | **201**, `Location: /api/v1/onboardings/{uuid}`, body `id, businessKey, status, title` + people fields (null when not sent) |
| same, plus optional `newHire, position, department, startDate (yyyy-MM-dd), mentor, itContact` | **201**, the people come back as sent; blank strings become null |
| title or business key blank, any text > 120 chars, body not JSON | **400** `VALIDATION` (message names the field: `title must not be blank`) |
| `startDate` not `yyyy-MM-dd` | **400** `VALIDATION`, `start date must be a date (yyyy-MM-dd)` |
| `GET /api/v1/onboardings/OB-7` (not a UUID) | **400** `VALIDATION`, `id must be a UUID` |
| `GET /api/v1/onboardings/{uuid}` missing | **404** `NOT_FOUND` |
| same business key again | **409** `DUPLICATE`; the first row stays (count is 1) |
| wrong `Content-Type` | **415** `UNSUPPORTED` |
| anything unmapped | **500** `INTERNAL`, `unexpected error` (details only in the log) |

Every error body is exactly `{"code", "message", "correlationId"}` (`ApiError`). `CorrelationFilter` runs first (`HIGHEST_PRECEDENCE`, before security): it keeps a safe `X-Correlation-Id` from the request or mints one, echoes it, and puts it in the MDC. The advice and the 401/403 handlers read that id; they never mint a second one. The id in the path is the UUID; the business key stays in the body.

Contract: `/swagger-ui.html`, spec at `/v3/api-docs`.

Messages are always English (`spring.web.locale: en`, fixed resolver), whatever `Accept-Language` the browser sends.

Compatibility: an optional new field stays on `/api/v1` — the V2 people fields are exactly that; an old client sending only key and title still gets 201. Renaming `title`, dropping `Location`, or changing a status token means `/api/v2`.

## Config and profiles

| File | Holds |
| --- | --- |
| `application.yaml` | shared: `ddl-auto: validate`, Flyway, error-leak off, actuator exposure, `spring.profiles.default: dev` |
| `application-dev.yaml` | laptop: `localhost:5433/css` (the compose database), `css`/`css`, `app.downstream.base-url: http://localhost:9090`, `timeout: 2s` |
| `application-prod.yaml` | `CSS_DB_URL` (or `CSS_DB_HOST`/`CSS_DB_PORT`/`CSS_DB_NAME`), `CSS_DB_USER`, `CSS_DB_PASSWORD`, `CSS_JWT_SECRET`, `APP_DOWNSTREAM_BASEURL` from the environment, no defaults; `timeout: 2s` |

`app.downstream` is bound by `DownstreamProperties` (`@ConfigurationProperties`). No URL literal lives in `src/main/java`. `server.port` is `${PORT:8080}`: the host sets `PORT`.

Actuator exposes only `health` (no details) and `info`. `env`, `beans`, `heapdump`, `shutdown`, `metrics` are 404.

## Downstream

| Call | Kind | When it times out (or 429 / 5xx / their 4xx) |
| --- | --- | --- |
| `POST {APP_DOWNSTREAM_BASEURL}/api/v1/onboarding-events` `{"businessKey","status":"DONE"}` — tells the IT access service the new hire is onboarded | **side effect after commit** | the row **stays DONE**, HR gets **200** `DONE`, the failure is logged with `correlationId=…`, and it is **not called again** for that transition |

- `OnboardingService.complete` commits `STARTED → DONE` first (`TransactionTemplate`), then calls the port once. It never returns 503 after a committed change.
- `HttpCompletionNotifier` uses `RestClient` built from `DownstreamProperties`; connect and read timeout are `app.downstream.timeout` (`2s` in dev and prod). One POST, no retry loop.
- Timeout, connection refused, 429 and 5xx → `DownstreamUnavailable`; other 4xx → `DownstreamRejected`. Both are `RuntimeException`s in `onboarding-domain`.
- The POST carries the same `X-Correlation-Id` as the request. The body has no title, name, IIN, password or token.
- Locked by tests: `HttpCompletionNotifierTest` (JDK `HttpServer` on `127.0.0.1` sleeping 1 s, client timeout 200 ms, no Spring; fast 503 called once; 400 → rejected), `CompletionSideEffectTest` (port times out → HTTP 200, row DONE, one call; MANAGER 403 → no call), `OnboardingServiceTest`.
- Log line (pattern in `application.yaml`): `WARN correlationId=ob-1a2b3c4d … downstream side effect failed for onboarding OB-7: downstream unavailable; status stays DONE, not retried`.

## Run — one command (Lab 6)

```
docker compose up -d --build
```

| Service | URL | What |
| --- | --- | --- |
| `frontend` | http://localhost:3000 | nginx: the auth page, proxies `/api`, `/actuator`, Swagger to the app (same origin, no CORS) |
| `app` | http://localhost:8080 | Spring Boot: API, `/swagger-ui.html`, `/actuator/health`, the same page |
| `pgadmin` | http://localhost:5050 | visual database UI. No login; server **CSS-3008 → Onboarding (css)** is preconfigured and opens without a password |
| `db` | `localhost:5433` | PostgreSQL 16, db/user/password `css`. Data lives in the `pgdata` volume |

Start order is enforced by healthchecks: `db` healthy → `app` healthy (`/actuator/health` is UP, Flyway has run) → `frontend`. `docker compose ps` shows the state.

```
docker compose ps                 # all four (healthy)
docker compose logs -f app        # Spring Boot log
docker compose down               # stop, keep the data
docker compose down -v            # stop and wipe the database volume
APP_PORT=8081 docker compose up -d   # if 8080 is taken on your laptop (also FRONTEND_PORT, PGADMIN_PORT, DB_PORT)
```

The app image is built by the multi-stage `Dockerfile`: it copies only the poms and `src`, runs `mvn package` on a Maven/JDK image, then keeps one jar on a JRE image, running as user `app`. No secret is in the image. Tests are not run inside the image build; CI runs them against PostgreSQL.

The image alone against PostgreSQL on the laptop (inside a container `localhost` is the container, so use `host.docker.internal`):

```
docker build -t onboarding .
docker run --rm -p 8080:8080 -e SPRING_DATASOURCE_URL=jdbc:postgresql://host.docker.internal:5433/css onboarding
curl -i localhost:8080/actuator/health   # 200 UP
curl -i localhost:8080/actuator/env      # 404
```

### Without Docker for the app (IDE / tests)

`./mvnw` is the Maven Wrapper: no Maven install needed. The `dev` profile expects the compose database on `localhost:5433`.

```
docker compose up -d db
./mvnw verify
./mvnw -pl onboarding-app -am spring-boot:run
TOKEN=$(curl -s -H 'Content-Type: application/json' -d '{"username":"nurlan","password":"hr-dev"}' localhost:8080/api/v1/auth/login | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
curl -i -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"businessKey":"OB-7","title":"New hire Alex"}' localhost:8080/api/v1/onboardings
```

## CI and CD — GitHub Actions

`.github/workflows/ci.yml`:

1. **verify** — every push and every pull request: `mvn -B -ntp verify` on Temurin 21 against a PostgreSQL 16 service container. No `-DskipTests`. A pull request stops here.
2. **docker** — pushes only: `docker compose up -d --build --wait`, then a smoke test (health UP, `env`/`heapdump` 404, page loads, login → 201, `/api/me` without token → 401, pgAdmin answers).
3. **deploy** (CD) — only a push to `main`, only after `verify` and `docker` are green: `curl -X POST $RENDER_DEPLOY_HOOK`. The hook is the GitHub secret `RENDER_DEPLOY_HOOK`, never in the file or the log. Auto-deploy on Render is off, so a red `main` never deploys.

## Server — Render

`render.yaml` (Blueprint): one Docker web service `onboarding-api` + one PostgreSQL `onboarding-db`. Render builds the `Dockerfile`; `healthCheckPath` is `/actuator/health`.

| Variable (names only in git) | Value lives in the Render dashboard |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev,prod` — `prod` reads everything below and wins; `dev` only adds the two classroom users so a reviewer can log in |
| `CSS_DB_HOST`, `CSS_DB_PORT`, `CSS_DB_NAME` | from the Render database; the app builds `jdbc:postgresql://HOST:PORT/NAME` (no password in the URL). `CSS_DB_URL`, if set, wins |
| `CSS_DB_USER`, `CSS_DB_PASSWORD` | from the Render database (not `css`/`css`) |
| `CSS_JWT_SECRET` | generated by Render, 32+ characters |
| `APP_DOWNSTREAM_BASEURL` | `http://127.0.0.1:9` in `render.yaml`: no real IT service, so Complete logs one WARN and stays DONE |

| | URL |
| --- | --- |
| API and page (same process) | https://onboarding-api-8oyj.onrender.com |
| Health | https://onboarding-api-8oyj.onrender.com/actuator/health |
| API docs | https://onboarding-api-8oyj.onrender.com/swagger-ui.html |
| Database created | 2026-12-11 (Render free PostgreSQL, Frankfurt; free databases expire after 30 days) |

Checked on 2026-12-11: health `UP`; `/actuator/env` and `/heapdump` 404; `/api/me` without token 401; wrong password 401; MANAGER create/start 200, complete 403; HR complete 200 `DONE`; the Render log shows the change and the downstream WARN with the same `correlationId`. The free instance sleeps after 15 minutes idle: the first request after that takes about a minute.

Production failure we already hit: without `CSS_JWT_SECRET` the app does not boot (`Could not resolve placeholder 'CSS_JWT_SECRET'`) — the fix is the dashboard value, never a default in git. Inside the image `localhost` is the container itself, not the laptop and not the database.

## Frozen

After the public health check is 200: bug fixes only until the defense — a failing test, a boot error from a missing env var, the README, the diagram, `CHANGELOG.md`. No new endpoint, table or third role.

## Team

See `TEAM.md`. Jira board: `docs/jira/` (import file and the board as it stands).
