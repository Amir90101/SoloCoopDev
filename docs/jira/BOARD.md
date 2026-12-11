# Jira board — project ONB (Onboarding)

Imported into Jira project **ONB** (board 35) on 2026-12-11. The importer creates epics first, so epics are ONB-1…6. Sprints 1–5 are closed, sprint 6 (Final) is active.


## ONB-1 · Lab 1-2: domain model and Spring Boot skeleton
*ONB Sprint 1 — Lab 1-2* (2026-09-28 → 2026-10-10) · **Done**

| Key | Type | Summary | Status | SP | Created | Resolved |
| --- | --- | --- | --- | --- | --- | --- |
| ONB-7 | Story | Onboarding id and sealed status (PLANNED, STARTED, DONE) | Done | 3 | 2026-09-28 | 2026-10-02 |
| ONB-8 | Story | Status table: two allowed moves, two forbidden with a reason | Done | 5 | 2026-09-28 | 2026-10-03 |
| ONB-9 | Story | Spring Boot 3.4 app: packages, Rule chain as @Bean, OnboardingService | Done | 5 | 2026-10-01 | 2026-10-08 |
| ONB-10 | Story | Onboarding table by hand and JDBC repository | Done | 5 | 2026-10-03 | 2026-10-10 |
| ONB-11 | Bug | Local PostgreSQL 17 already owns port 5432 | Done | 1 | 2026-10-09 | 2026-10-10 |

## ONB-2 · Lab 3: JPA / Hibernate and Flyway
*ONB Sprint 2 — Lab 3* (2026-10-12 → 2026-10-24) · **Done**

| Key | Type | Summary | Status | SP | Created | Resolved |
| --- | --- | --- | --- | --- | --- | --- |
| ONB-12 | Story | OnboardingEntity and OnboardingJpa (persist, flush, count) | Done | 5 | 2026-10-12 | 2026-10-20 |
| ONB-13 | Story | Flyway V1 creates the onboarding table | Done | 3 | 2026-10-14 | 2026-10-22 |
| ONB-14 | Story | Mock the outbound CompletionNotifier port in a unit test | Done | 2 | 2026-10-19 | 2026-10-23 |
| ONB-15 | Bug | Hibernate: Unable to locate persister for OnboardingEntity | Done | 1 | 2026-10-23 | 2026-10-24 |

## ONB-3 · Lab 4: REST contract, errors, profiles, Actuator
*ONB Sprint 3 — Lab 4* (2026-10-26 → 2026-11-07) · **Done**

| Key | Type | Summary | Status | SP | Created | Resolved |
| --- | --- | --- | --- | --- | --- | --- |
| ONB-16 | Story | POST and GET /api/v1/onboardings (201 + Location, 404) | Done | 5 | 2026-10-26 | 2026-11-03 |
| ONB-17 | Story | One error body: code, message, correlationId (400, 404, 409, 500) | Done | 5 | 2026-10-27 | 2026-11-05 |
| ONB-18 | Story | springdoc, Actuator health/info only, dev and prod profiles | Done | 3 | 2026-10-29 | 2026-11-07 |

## ONB-4 · Lab 5: Spring Security, JWT, two roles, the page
*ONB Sprint 4 — Lab 5* (2026-11-09 → 2026-11-21) · **Done**

| Key | Type | Summary | Status | SP | Created | Resolved |
| --- | --- | --- | --- | --- | --- | --- |
| ONB-19 | Story | Login returns a 15-minute HS256 JWT; two dev users with BCrypt | Done | 5 | 2026-11-09 | 2026-11-16 |
| ONB-20 | Story | Locked action: only HR completes an onboarding | Done | 5 | 2026-11-10 | 2026-11-18 |
| ONB-21 | Story | Auth page: login, /api/me, token only in a JS variable | Done | 5 | 2026-11-12 | 2026-11-21 |

## ONB-5 · Lab 6: one-command stack and CI
*ONB Sprint 5 — Lab 6* (2026-11-23 → 2026-12-05) · **Done**

| Key | Type | Summary | Status | SP | Created | Resolved |
| --- | --- | --- | --- | --- | --- | --- |
| ONB-22 | Story | docker compose: db, app, frontend (nginx), pgAdmin with healthchecks | Done | 5 | 2026-11-23 | 2026-11-28 |
| ONB-23 | Story | GitHub Actions: mvn verify on PostgreSQL 16 + compose smoke test | Done | 3 | 2026-11-24 | 2026-11-28 |
| ONB-24 | Bug | Frontend healthcheck fails: localhost resolves to ::1 | Done | 1 | 2026-11-27 | 2026-11-28 |
| ONB-25 | Bug | Port 8080 already allocated on the laptop | Done | 1 | 2026-11-28 | 2026-11-28 |
| ONB-26 | Task | Postman collection and defense notes | Done | 2 | 2026-11-28 | 2026-11-28 |

## ONB-6 · Final: integration, delivery to the server, freeze
*ONB Sprint 6 — Final* (2026-12-07 → 2026-12-19) · **In Progress**

| Key | Type | Summary | Status | SP | Created | Resolved |
| --- | --- | --- | --- | --- | --- | --- |
| ONB-27 | Story | Two Maven modules: domain compiles without spring-web | Done | 3 | 2026-12-07 | 2026-12-11 |
| ONB-28 | Story | CorrelationFilter at HIGHEST_PRECEDENCE, id in MDC and every log line | Done | 3 | 2026-12-08 | 2026-12-11 |
| ONB-29 | Story | Notify the IT access service with RestClient (side effect after commit) | Done | 5 | 2026-12-08 | 2026-12-11 |
| ONB-30 | Story | Frontend: board of onboardings with status steps and activity log | Done | 3 | 2026-12-09 | 2026-12-11 |
| ONB-31 | Story | Delivery: JRE image as user app, PORT, CI verify + CD job, render.yaml, CHANGELOG | Done | 5 | 2026-12-09 | 2026-12-11 |
| ONB-32 | Story | Deploy to Render: web service + PostgreSQL, env vars, deploy hook secret | To Do | 3 | 2026-12-11 | — |
| ONB-33 | Task | Defense check on the public URL | To Do | 1 | 2026-12-11 | — |
| ONB-34 | Task | Feature freeze: bug fixes, README, CHANGELOG only | To Do | 1 | 2026-12-11 | — |
