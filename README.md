# Onboarding: статусы адаптации нового сотрудника

## Product

We build an internal onboarding tool. People track **onboardings** (one per new hire).

## Core item

An onboarding has a surrogate `OnboardingId` (UUID), a human business key (`OB-7`), a title and an `OnboardingStatus`.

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

## Packages

```
  security: SecurityConfig (filter chain, JWT encoder/decoder, dev users), TokenService, JsonSecurityErrors

  dto          client                     handler                  config
  (unused)     LoggingCompletionNotifier  OnboardingController     Application
               DownstreamProperties       request/response/error   
                                                        RuleConfig
                                                        OnboardingService (@Service)
       \            \                     /                |
        \            \                   /           injects Rule
         \            \                 /
                     domain                          persistence
        OnboardingId  OnboardingStatus  OnboardingPolicy   OnboardingEntity (@Entity)
        Rule: TransitionRule, NotStartedCannotFinish, ChainRule   OnboardingJpa (EntityManager)
        CompletionNotifier (port)  DuplicateOnboarding           OnboardingMapper
                     (no Spring, no java.sql, no jakarta.persistence)
```

`handler` holds the JSON records and the one advice that picks 400/404/409/415/500.

Arrows point inward. `domain` imports neither `org.springframework`, `java.sql` nor `jakarta.persistence`.

## Schema

Flyway owns the schema: `src/main/resources/db/migration/V1__create_onboarding.sql` runs on startup, then Hibernate checks the entity against it (`ddl-auto: validate`). Hibernate never creates or alters tables.

- `onboarding.status` CHECK lists `PLANNED`, `STARTED`, `DONE` — the same tokens as `OnboardingStatus` and the status table above.
- A schema change is a new file (`V2__...sql`). A migration that already ran is never edited.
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

### Auth page

`http://localhost:8080/`, served from `src/main/resources/static/` by the same process. Log in, see your name and role from `GET /api/me`, create / read / start an onboarding, try **Complete** (MANAGER sees 403 and the unchanged status, HR sees DONE), log out (the next call is 401). The token lives in a JavaScript variable only: not in the URL, not in `localStorage`, not on the page.

## REST API (v1)

| Call | Result |
| --- | --- |
| `POST /api/v1/onboardings` `{"businessKey":"OB-7","title":"New hire Alex"}` + `Authorization: Bearer …` | **201**, `Location: /api/v1/onboardings/{uuid}`, body `id, businessKey, status, title` |
| title or business key blank, title > 120 chars, body not JSON | **400** `VALIDATION` (message names the field: `title must not be blank`) |
| `GET /api/v1/onboardings/OB-7` (not a UUID) | **400** `VALIDATION`, `id must be a UUID` |
| `GET /api/v1/onboardings/{uuid}` missing | **404** `NOT_FOUND` |
| same business key again | **409** `DUPLICATE`; the first row stays (count is 1) |
| wrong `Content-Type` | **415** `UNSUPPORTED` |
| anything unmapped | **500** `INTERNAL`, `unexpected error` (details only in the log) |

Every error body is exactly `{"code", "message", "correlationId"}`. `X-Correlation-Id` from the request is echoed; if missing, a new one is minted. The id in the path is the UUID; the business key stays in the body.

Contract: `/swagger-ui.html`, spec at `/v3/api-docs`.

Compatibility: an optional new field stays on `/api/v1`. Renaming `title`, dropping `Location`, or changing a status token means `/api/v2`.

## Config and profiles

| File | Holds |
| --- | --- |
| `application.yaml` | shared: `ddl-auto: validate`, Flyway, error-leak off, actuator exposure, `spring.profiles.default: dev` |
| `application-dev.yaml` | laptop: `localhost:5433/css` (the compose database), `css`/`css`, `app.downstream.base-url: http://localhost:9090`, `timeout: 2s` |
| `application-prod.yaml` | `CSS_DB_URL`, `CSS_DB_USER`, `CSS_DB_PASSWORD`, `CSS_DOWNSTREAM_URL` from the environment, no defaults |

`app.downstream` is bound by `DownstreamProperties` (`@ConfigurationProperties`). No URL literal lives in `src/main/java`. Production runs with `SPRING_PROFILES_ACTIVE=prod`.

Actuator exposes only `health` (no details) and `info`. `env`, `beans`, `heapdump`, `shutdown` are 404.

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

The app image is built by the multi-stage `Dockerfile`: `./mvnw package` on a JDK image, then only the jar on a JRE image, running as a non-root user. Tests are not run inside the image build; CI runs them against PostgreSQL.

### Without Docker for the app (IDE / tests)

`./mvnw` is the Maven Wrapper: no Maven install needed. The `dev` profile expects the compose database on `localhost:5433`.

```
docker compose up -d db
./mvnw verify
./mvnw spring-boot:run
TOKEN=$(curl -s -H 'Content-Type: application/json' -d '{"username":"nurlan","password":"hr-dev"}' localhost:8080/api/v1/auth/login | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
curl -i -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"businessKey":"OB-7","title":"New hire Alex"}' localhost:8080/api/v1/onboardings
```

## CI — GitHub Actions

`.github/workflows/ci.yml` runs on every push and pull request:

1. **test** — `./mvnw -B verify` against a PostgreSQL 16 service container (all 63 tests). Surefire reports are kept as a build artifact.
2. **docker** — `docker compose up -d --build --wait`, then a smoke test: health is UP, the page loads through the frontend, login → token → `POST` is 201, `/api/me` without a token is 401, pgAdmin answers.

The result shows on the pull request as a green check or a red cross with the failing step.

## Team

See `TEAM.md`.
