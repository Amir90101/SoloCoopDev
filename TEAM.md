# Team split

Two people, two roles. Each commits under their own name.

## Role A — domain and tests

Owns `onboarding-domain/`, README sections Product / Core item / Status table / Forbidden.

- Lab 1: `OnboardingId`, `OnboardingStatus`, `OnboardingPolicy` (first as a plain `switch`), `OnboardingPolicyTest`, `OnboardingIdTest`, README.
- Lab 2: extract `Rule`, `TransitionRule`, `NotStartedCannotFinish`, `ChainRule`. No Spring imports.
- Lab 3 week 4: four-row `@CsvSource`, mocked port test (`OnboardingServiceTest`), `DomainPurityTest`.

## Role B — Spring, SQL, JDBC

Owns `config/`, `client/`, `persistence/`, `db/migration/`, the poms, `docker-compose.yml`, `OnboardingPersistenceTest`.

- Lab 2: parent POM, `Application`, `RuleConfig` (`@Bean Rule`), `OnboardingService`, package diagram, PR.
- Lab 3 week 5: table by hand, rollback proved in psql, `DuplicateOnboarding` handling, two count tests.
- Lab 3 week 6: `schema.sql` file, `OnboardingJdbc` with `?` placeholders.
- Lab 3 week 6 (JPA): `OnboardingEntity`, `OnboardingJpa` (`persist`, `flush`, `count`), `OnboardingMapper`, `ddl-auto: validate`.
- Lab 3 week 7 (Flyway): `schema.sql` becomes `V1__create_onboarding.sql`, tests `DELETE FROM` instead of `DROP`.

## Lab 4

- Role B — `handler/` (controller, records, `ApiExceptionHandler`), `application*.yaml`, `DownstreamProperties`, actuator, `OnboardingApiTest`, `ActuatorTest`, `DevProfileTest`.
- Role A — `Onboarding`, `OnboardingNotFound` in `domain`, `OnboardingControllerTest` (201/400/404/409/correlation id), `DomainPurityTest` (no `jakarta.validation`, no `ResponseEntity`).

## Lab 5

- Role B — `security/` (filter chain, `TokenService`, JSON 401/403), `AuthController`, `MeController`, `start`/`complete` endpoints, yaml secret, `OnboardingApiTest`.
- Role A — `TransitionNotAllowed` in `domain`, the auth page in `static/`, `SecurityRulesTest`, `TokenServiceTest`, README rules table.

## Contract between the roles

- `Rule.check(OnboardingStatus from, OnboardingStatus to)` throws `IllegalStateException`.
- `OnboardingStatus.code()` / `fromCode(String)` give the text stored in the `status` column.
- `CompletionNotifier.completed(String businessKey)` is the outbound port.
- `DuplicateOnboarding` is unchecked and lives in `domain`.

## Final

- Role B — `onboarding-app` module split, `CorrelationFilter`, `HttpCompletionNotifier` (RestClient), Dockerfile, CI/CD, `render.yaml`.
- Role A — `onboarding-domain` module, `DownstreamUnavailable` / `DownstreamRejected`, `HttpCompletionNotifierTest`, the frontend board, README Downstream / Architecture, `CHANGELOG.md`.

## Branches and PRs (Jira project ONB, see `docs/jira/`)

| Lab | Branch | PR title |
| --- | --- | --- |
| 1–2 | `main` (first commit) | `ONB-7 ONB-8 ONB-9 ONB-10 statuses, policy, Spring Boot, JDBC` |
| 3 | `lab3-jpa-flyway` | `ONB-12 ONB-13 ONB-14 JPA and Flyway` |
| 4 | `lab4-rest-config` | `ONB-16 ONB-17 ONB-18 REST contract and config` |
| 5 | `lab5-security` | `ONB-19 ONB-20 ONB-21 Spring Security and auth page` |
| 6 | `lab6-docker-ci` | `ONB-22 ONB-23 ONB-26 Docker Compose, pgAdmin, CI` |
| Final | `ONB-31-final-delivery` | `ONB-27 ONB-28 ONB-29 ONB-30 ONB-31 modules, correlation id, RestClient, frontend, CD` |

Each PR is reviewed by the other person. Role A also owns the week 4 tests inside the Lab 3 PR (separate commits).
