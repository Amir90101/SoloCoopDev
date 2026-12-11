# Changelog

All notable changes to Onboarding. Jira keys are from project `ONB`.

## [1.0.0] — 2026-12-11 · Final (Rating 2)

### Added
- Two Maven modules: `onboarding-domain` (JDK only, no `spring-web`) and `onboarding-app` (ONB-27).
- `dto` package: request/response records, `ApiError`, `OnboardingCompletedEvent` (ONB-27).
- `CorrelationFilter` at `HIGHEST_PRECEDENCE`: one id per request, echoed, kept in the MDC, printed as `correlationId=` on every log line, sent on the outbound POST (ONB-28).
- `HttpCompletionNotifier`: `RestClient` with connect/read timeout from `DownstreamProperties`; side effect after commit; `DownstreamUnavailable` / `DownstreamRejected` in the domain (ONB-29).
- People on the record: Flyway `V2__onboarding_people.sql` and optional `newHire, position, department, startDate, mentor, itContact` on create and read; same `/api/v1`, old clients unaffected (ONB-30).
- Web app redesign: sign-in screen, sidebar, dashboard, onboardings table with filters, detail panel with status steps, team and stage checklist, create form, People & roles, activity log (ONB-30).
- CD job (push to `main` only, after green `verify`), `render.yaml`, `server.port: ${PORT:8080}` (ONB-31).

### Fixed
- Error responses sent `X-Correlation-Id` twice (filter + advice); now only the filter sets it.
- Validation messages followed the browser language (Russian in a Russian browser); fixed to English.

### Changed
- Not-exposed actuator endpoints (`env`, `beans`, `heapdump`, `shutdown`, `metrics`) answer 404 instead of 401.
- Docker image: copies only poms and `src`, runs as user `app`.
- Prod downstream URL is `APP_DOWNSTREAM_BASEURL`; timeout fixed at `2s`.
- CI job `verify` runs `mvn -B -ntp verify`; the compose smoke test runs on pushes only.

## [0.6.0] — 2026-11-28 · Lab 6
### Added
- `docker compose up -d --build`: PostgreSQL 16, app, nginx frontend, pgAdmin (ONB-22).
- GitHub Actions: tests on PostgreSQL 16 and a compose smoke test (ONB-23).
- Postman collection and defense notes (ONB-26).
### Fixed
- Frontend healthcheck used `localhost` (IPv6) (ONB-24). Host ports are configurable (ONB-25).

## [0.5.0] — 2026-11-21 · Lab 5
### Added
- Login with a 15-minute HS256 JWT, two dev users with BCrypt (ONB-19).
- Locked action `complete` for HR only: URL rule + `@PreAuthorize`, JSON 401/403 (ONB-20).
- The auth page at `/` (ONB-21).

## [0.4.0] — 2026-11-07 · Lab 4
### Added
- `POST` / `GET /api/v1/onboardings`, 201 + `Location`, 400/404/409/500 with one error body (ONB-16, ONB-17).
- springdoc, Actuator health/info, dev and prod profiles (ONB-18).

## [0.3.0] — 2026-10-24 · Lab 3
### Added
- JPA entity and repository, `ddl-auto: validate` (ONB-12); Flyway `V1` (ONB-13); mocked outbound port (ONB-14).
### Fixed
- `@EntityScan` for entities outside the `Application` package (ONB-15).

## [0.2.0] — 2026-10-10 · Labs 1–2
### Added
- `OnboardingId`, sealed `OnboardingStatus`, `OnboardingPolicy`, `Rule` chain (ONB-7, ONB-8).
- Spring Boot 3.4 skeleton and JDBC repository (ONB-9, ONB-10).
