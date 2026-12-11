# Шпаргалка · Lab 5 — Spring Security + JWT + страница входа

Проект: **Onboarding** (статусы адаптации: PLANNED → STARTED → DONE). Роли: **MANAGER**, **HR**. Закрытое действие: **complete** (только HR). Issuer: `onboarding`.

---

## 1. Суть лабы одной фразой

Раньше любой мог вызвать любой URL. Теперь API отвечает на два вопроса:

| Вопрос | Термин | Ошибка |
|---|---|---|
| «Кто ты?» | **Аутентификация** (authentication) | **401** Unauthorized |
| «Тебе можно?» | **Авторизация** (authorization) | **403** Forbidden |

Правило: **401 — «я тебя не знаю»**, **403 — «знаю, но нельзя»**.

Пользователь один раз вводит пароль на `/api/v1/auth/login`, получает **JWT-токен** и дальше шлёт его в каждом запросе: `Authorization: Bearer <токен>`.

---

## 2. Таблица правил (её проверяют тесты, она есть в README)

| Действие | MANAGER | HR | Без токена |
|---|---|---|---|
| `POST /api/v1/auth/login` | все | все | можно |
| Создать / прочитать onboarding | да | да | 401 |
| `POST /{id}/start` (PLANNED→STARTED) | да | да | 401 |
| **`POST /{id}/complete`** (STARTED→DONE) | **403** | да | 401 |
| `GET /api/me` | да | да | 401 |
| `/actuator/health`, `/actuator/info` | все | все | можно |
| Страница `/`, `app.js`, `app.css` | все | все | можно |
| Swagger `/swagger-ui.html`, `/v3/api-docs/**` | все | все | можно |
| Всё остальное | 403 | 403 | 401 |

**Зачем `start`?** Новая запись создаётся в PLANNED, а правило Lab 1 запрещает PLANNED → DONE. Без `start` HR нечего было бы завершать.

**HR завершает PLANNED** → `409 TRANSITION_NOT_ALLOWED`. Безопасность пропустила, но бизнес-правило сказало «нет». Строка не меняется.

---

## 3. Как идёт запрос (схема для доски)

```
Клиент (страница / Postman / curl)
   │  Authorization: Bearer eyJ...
   ▼
┌──────────────── Spring Security (фильтры) ────────────────┐
│ 1. Есть заголовок Bearer?          нет → 401              │
│ 2. Три куска base64url?            нет → 401              │
│ 3. Подпись нашим секретом?         нет → 401              │
│ 4. Не истёк? iss = onboarding?     нет → 401              │
│ 5. Роль подходит под правило?      нет → 403              │
└───────────────────────────────────────────────────────────┘
   │ да
   ▼
OnboardingController → OnboardingService (@PreAuthorize) → Policy (домен) → БД
```

Проверки 1–4 = «кто ты?» → 401. Проверка 5 = «можно?» → 403. **Контроллер и база при этом не трогаются.**

---

## 4. JWT — что это

Три куска через точку: `header.payload.signature`.

```json
header:  { "alg": "HS256" }
payload: { "iss": "onboarding", "sub": "nurlan", "roles": ["HR"],
           "iat": 1795249200, "exp": 1795250100 }
```

| Поле | Что значит |
|---|---|
| `iss` | кто выдал — наш API. Токен другого API (`helpdesk`) отклоняется |
| `sub` | кому выдан — имя пользователя |
| `roles` | роли **без** `ROLE_` (Spring добавит префикс сам) |
| `iat` / `exp` | когда выдан / когда истекает (через 15 минут) |
| подпись | HMAC-SHA256 нашим секретом. Подделать без секрета нельзя |

- **Payload читается кем угодно** (это base64, не шифрование), поэтому там **нет** пароля, ИИН, телефона.
- **Почему нельзя поменять роль в токене:** подпись посчитана от старого текста. Новый текст → нужна новая подпись → нужен секрет → его нет → 401.
- **Почему 15 минут:** токен нельзя отозвать до `exp`. Украли — работает недолго.
- **Logout** = клиент просто выбрасывает токен.

**HS256** — один общий секрет и подписывает, и проверяет. Секрет минимум 32 байта (256 бит), иначе приложение не стартует.

---

## 5. Файлы — что где и зачем

### `security/` (новый пакет)
| Файл | Что делает |
|---|---|
| `SecurityConfig` | цепочка фильтров (правила), dev-пользователи, BCrypt, `JwtEncoder`/`JwtDecoder`, `AuthenticationManager`, `@EnableMethodSecurity` |
| `TokenService` | собирает claims (`iss`, `sub`, `iat`, `exp`, `roles`) и подписывает HS256 |
| `JwtProperties` | читает `app.jwt.secret / issuer / lifetime` из yaml. Секрет < 32 байт → исключение на старте |
| `JsonSecurityErrors` | пишет 401/403 в нашем формате `{code, message, correlationId}` |

### `handler/`
| Файл | Что делает |
|---|---|
| `AuthController` | `POST /api/v1/auth/login` → проверяет пароль → выдаёт токен |
| `LoginRequest` / `TokenResponse` | тело логина (`@NotBlank`) / ответ (`accessToken`, `Bearer`, `900`) |
| `MeController` | `GET /api/me` → имя и роли из токена |
| `OnboardingController` | + `start` и `complete`; актор = `Authentication.getName()` |
| `ApiExceptionHandler` | + `BadCredentials` → 401, `AccessDenied` → 403, `TransitionNotAllowed` → 409 |
| `CorrelationId` | общий хелпер: вернуть `X-Correlation-Id` клиента или создать новый |

### `domain/`
- `TransitionNotAllowed` — запрещённый переход (наследник `IllegalStateException`). **Spring в домене по-прежнему нет.**

### `config/OnboardingService`
- `start(id, actor)` и `complete(id, actor)`; на `complete` стоит `@PreAuthorize("hasRole('HR')")`.

### `resources/static/`
- `index.html`, `app.css`, `app.js` — наша страница входа на `http://localhost:8080/`.

---

## 6. Ключевые куски кода (и что сказать)

### Цепочка правил — порядок важен (как if/else, первое совпадение побеждает)
```java
.requestMatchers(POST, "/api/v1/auth/login").permitAll()
.requestMatchers(GET, "/actuator/health", "/actuator/info").permitAll()
.requestMatchers(GET, "/", "/index.html", "/app.css", "/app.js", "/favicon.svg").permitAll()
.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
.requestMatchers(POST, "/api/v1/onboardings/*/complete").hasRole("HR")   // узкое — ВЫШЕ
.requestMatchers(GET, "/api/me").hasAnyRole("MANAGER", "HR")
.requestMatchers("/api/v1/**").hasAnyRole("MANAGER", "HR")               // широкое — НИЖЕ
.anyRequest().denyAll()
```
- **Если широкое правило поставить выше**, MANAGER на `complete` совпадёт с `/api/v1/**` и получит 200. Это ошибка.
- **`denyAll()`, а не `authenticated()`**: если кто-то добавит новый эндпоинт и забудет правило, он будет закрыт, а не открыт всем.
- Страница открыта **точными** путями, а не `/**`, чтобы случайно не открыть `/api`.

### Остальные настройки цепочки
```java
.oauth2ResourceServer(o -> o.jwt(...))   // каждый запрос: Bearer токен, проверяет JwtDecoder
.csrf(disable)                           // CSRF — про cookie; у нас токен в заголовке
.sessionManagement(STATELESS)            // без сессий: каждый запрос сам несёт токен
.formLogin(disable).httpBasic(disable)   // нет формы Spring и нет Basic
```

### Роли из токена
```java
roles.setAuthoritiesClaimName("roles");  // читать claim "roles", а не "scope"
roles.setAuthorityPrefix("ROLE_");        // "HR" → "ROLE_HR"
```
`hasRole("HR")` ищет `ROLE_HR`. Без префикса **каждый** HR получал бы 403.

### Логин
```java
Authentication user = auth.authenticate(
    UsernamePasswordAuthenticationToken.unauthenticated(username, password));
return new TokenResponse(tokens.issue(user), "Bearer", 900);
```
`AuthenticationManager` → `DaoAuthenticationProvider` → находит пользователя в `UserDetailsService` и сравнивает BCrypt-хеш. Неверно → `BadCredentialsException` → advice → **401 `bad username or password`** (одно сообщение и для «нет такого юзера», и для «неверный пароль»: иначе можно перебором узнать существующие логины).

### Кто сделал действие
```java
@PostMapping("/{id}/complete")
public OnboardingResponse complete(@PathVariable UUID id, Authentication auth) {
  return OnboardingResponse.from(service.complete(new OnboardingId(id), auth.getName()));
}
```
Имя берётся **из проверенного токена** (`sub`), а не из JSON: в JSON клиент может написать что угодно. Лог: `onboarding OB-338 STARTED -> DONE by nurlan`.

### Второй замок
```java
@PreAuthorize("hasRole('HR')")
public Onboarding complete(OnboardingId id, String actor) { ... }
```
Если завтра кто-то добавит второй контроллер и забудет URL-правило, сервис всё равно не пустит MANAGER. Работает благодаря `@EnableMethodSecurity`.

### Почему отдельный JsonSecurityErrors
401/403 случаются **в фильтрах, до контроллера**, поэтому `@RestControllerAdvice` их не видит, и по умолчанию тело ответа пустое. `AuthenticationEntryPoint` (401) и `AccessDeniedHandler` (403) пишут наш JSON.

---

## 7. Пароли и секрет

- **BCrypt** через `PasswordEncoderFactories.createDelegatingPasswordEncoder()`. Хранится `{bcrypt}$2a$10$...`.
- Хеш — односторонняя функция: из хеша пароль не получить.
- Два хеша одного пароля **разные** (каждый раз новая соль), но `matches()` вернёт true для обоих.
- BCrypt **специально медленный**: перебор занимает годы.
- `{noop}` = пароль хранится как есть → лаба не засчитывается.

**Dev-пользователи** (только профиль `dev`, `InMemoryUserDetailsManager`):
- `aliya` / `manager-dev` → MANAGER
- `nurlan` / `hr-dev` → HR

В prod их нет: пустой список пользователей. Таблица пользователей будет позже.

**Секрет JWT:**

| Файл | Значение |
|---|---|
| `application-dev.yaml` | `app.jwt.secret: dev-only-onboarding-jwt-secret-change-me-0123456789` (учебный) |
| `application-prod.yaml` | `app.jwt.secret: ${CSS_JWT_SECRET}` (из окружения, без значения по умолчанию) |
| `application.yaml` | `issuer: onboarding`, `lifetime: 15m`, секрета нет |
| `src/main/java` | секрета нет |

Кто знает секрет — может выпустить токен на любого пользователя с любой ролью. Поэтому секрет = пароль от всей системы.

---

## 8. Страница входа (`http://localhost:8080/`)

- **Своя, не Spring-овская** (форма Spring выключена).
- **До входа видно:** название продукта, таблицу ролей, dev-логины с пометкой «dev only».
- **Логин:** `POST /api/v1/auth/login` с JSON. Ошибка → показывает `401 · UNAUTHENTICATED · bad username or password · correlationId`.
- **Токен хранится только в JS-переменной `token`:** не в `localStorage` (его может прочитать любой скрипт, XSS), не в URL (попадает в логи и историю), не на странице.
- **Роль показывается из `GET /api/me`**, а не из того, что ввёл пользователь.
- **Каждый запрос шлёт `X-Correlation-Id`** (`ob-xxxxxxxx`). Ошибки показываются как `code · message · correlationId`.
- **Complete от MANAGER** → 403, затем страница сама перечитывает запись и пишет «status is still STARTED».
- **Logout** → `token = null` → следующий запрос 401.
- **CORS не нужен:** страница и API на одном адресе (same-origin).

---

## 9. Тесты (63, все зелёные)

| Тест | Что доказывает |
|---|---|
| `SecurityRulesTest` (`@WebMvcTest` + `@Import(SecurityConfig)`) | без токена 401 и сервис не вызван; MANAGER на complete 403 и сервис не вызван; HR на complete 200 и актор = `nurlan` (даже если в JSON написан другой); `Bearer hello` 401; `/api/me`; логин 200/401/400 |
| `TokenServiceTest` (без Spring) | выдал токен → расшифровал тем же секретом: `sub`, `roles=["HR"]`, `iss`, `exp` в будущем, 15 минут. Чужой секрет, чужой issuer и короткий секрет отклоняются |
| `OnboardingControllerTest` | все коды Lab 4 (201/400/404/409/415/500) теперь с токеном. Пустой title → 400, сервис не вызван |
| `OnboardingApiTest` (живое приложение + БД) | настоящий логин; дубликат 409 и count = 1; без токена 401 и строки нет; MANAGER 403 и в БД STARTED; HR 200 DONE; `@PreAuthorize` блокирует MANAGER прямо на сервисе |
| `ActuatorTest` | health/info открыты; env/beans/heapdump/shutdown → 401; страница наша; Swagger открыт и содержит 401/403 |

**`jwt()` в тестах** — подставляет «уже проверенный» токен с нужными ролями, ничего не подписывая. Без `jwt()` запрос анонимный. Отключать фильтры (`addFilters = false`) нельзя — это провал лабы.

---

## 10. Postman — как показывать

> Честно: при разработке я проверял через автотесты и браузер, не через Postman. Для защиты я сделал готовую коллекцию: `postman/Onboarding-Lab5.postman_collection.json`.

### Импорт
1. Postman → **Import** → выбрать файл `postman/Onboarding-Lab5.postman_collection.json`.
2. Запустить приложение (см. раздел 12).
3. Либо открыть **Runner** и запустить коллекцию целиком (все 20 запросов с проверками, увидишь зелёные тесты), либо нажимать по одному сверху вниз.

### Что внутри
- Переменные коллекции: `baseUrl` = `http://localhost:8080`, `managerToken`, `hrToken`, `onboardingId`, `businessKey`.
- Запросы логина **сами сохраняют токен** в переменную (вкладка **Tests**: `pm.collectionVariables.set('managerToken', ...)`).
- Create **сам сохраняет `onboardingId`**.
- Ко всем запросам автоматически добавляется `X-Correlation-Id: pm-xxxx` (Pre-request script коллекции).

| # | Запрос | Ожидание |
|---|---|---|
| 01 | GET health без токена | 200 UP |
| 02–03 | login неверный пароль / неизвестный юзер | 401, одно сообщение |
| 04–05 | login aliya / nurlan | 200, `Bearer`, 900, токены сохранены |
| 06 | GET /api/me (MANAGER) | aliya, `ROLE_MANAGER` |
| 07 | create без токена | 401 `valid token required` |
| 08 | create (MANAGER) | 201 + Location, PLANNED |
| 09 | тот же ключ ещё раз | 409 DUPLICATE |
| 10 | пустой title | 400 `title must not be blank` |
| 11–13 | read по id / по `OB-7` / несуществующий UUID | 200 / 400 / 404 |
| 14 | complete PLANNED (HR) | 409 TRANSITION_NOT_ALLOWED |
| 15 | start (MANAGER) | 200 STARTED |
| 16 | **complete (MANAGER)** | **403 FORBIDDEN** |
| 17 | read после 403 | всё ещё STARTED |
| 18 | **complete (HR)** | **200 DONE** |
| 19 | `Bearer hello` | 401 |
| 20 | /actuator/env без токена | 401 |

### Если делать руками (без коллекции)
1. **Логин:** `POST http://localhost:8080/api/v1/auth/login` → вкладка **Body** → **raw** → **JSON** → `{"username":"nurlan","password":"hr-dev"}` → Send → скопировать `accessToken`.
2. **Запрос с токеном:** вкладка **Authorization** → Type **Bearer Token** → вставить токен. (Postman сам добавит заголовок `Authorization: Bearer ...`.)
3. **Посмотреть, что внутри токена:** вставить его на jwt.io (только dev-токен!), показать `iss`, `sub`, `roles`, `exp`. Объяснить: прочитать может любой, подделать нельзя.
4. **Показать подделку:** поменять одну букву в середине токена → Send → 401.

### curl (если Postman нет)
```bash
TOKEN=$(curl -s -H 'Content-Type: application/json' \
  -d '{"username":"aliya","password":"manager-dev"}' \
  localhost:8080/api/v1/auth/login | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
curl -i -H "Authorization: Bearer $TOKEN" localhost:8080/api/me
```

---

## 11. Вопросы преподавателя → ответы

1. **401 или 403, когда MANAGER завершает onboarding?** — 403. Токен валиден, мы знаем, кто это; роль не подходит.
2. **Где лежит `Authentication` и кто её туда положил?** — В `SecurityContext`. Положил фильтр `BearerTokenAuthenticationFilter` после проверки токена.
3. **Почему два BCrypt-хеша одного пароля разные?** — Каждый раз новая соль. SHA-256 без соли быстрый, и один пароль = один хеш (радужные таблицы).
4. **`hasRole("HR")` или `hasAuthority("HR")`?** — `hasRole("HR")` ищет `ROLE_HR` — совпадает. `hasAuthority("HR")` ищет точную строку `HR` — не совпадёт.
5. **Когда нужен CSRF?** — Когда браузер сам шлёт cookie. У нас токен в заголовке, поэтому CSRF выключен.
6. **Что такое CORS и почему не `*`?** — Какие чужие сайты (origin) может пускать браузер. Это не проверка логина. Страница у нас на том же адресе, поэтому CORS не нужен. `*` открыл бы API для любого сайта.
7. **Почему в токене нельзя хранить ИИН/пароль?** — Payload читается кем угодно, подпись защищает от изменения, а не от чтения.
8. **Почему 15 минут, а не день?** — Токен нельзя отозвать до `exp`. Украденный токен быстро умирает.
9. **Почему не HTTP Basic?** — Basic шлёт пароль в каждом запросе (base64 — это не шифрование). У нас пароль идёт один раз.
10. **Зачем `denyAll()` в конце?** — Всё, что не описано, закрыто. Забытый эндпоинт не станет публичным.
11. **Что будет, если поменять местами правила complete и `/api/v1/**`?** — MANAGER получит 200 на complete: широкое правило совпадёт первым.
12. **Зачем `@PreAuthorize`, если есть URL-правило?** — Второй замок на самом методе: новый контроллер не сможет «забыть» роль.
13. **Откуда берётся имя того, кто выполнил действие?** — `Authentication.getName()` = `sub` из подписанного токена. Не из JSON.
14. **Почему одно сообщение для «нет юзера» и «неверный пароль»?** — Иначе по разным ответам можно узнать существующие логины.
15. **Почему `@RestControllerAdvice` не ловит 401/403?** — Они случаются в фильтрах до контроллера. Для них — `AuthenticationEntryPoint` и `AccessDeniedHandler`.
16. **Что если секрет утечёт?** — Можно выпустить токен на любого с ролью HR. Нужно сменить секрет (все токены станут недействительны).
17. **Почему токен на странице не в `localStorage`?** — Его прочитает любой JS на странице (XSS) и он переживает закрытие вкладки. Переменная живёт только пока открыта страница.
18. **Чем `starter-oauth2-resource-server` отличается от `oauth2-client`?** — Resource server проверяет токены (наш случай, мы сами их выдаём). Client — это «войти через Google».
19. **Что такое STATELESS?** — Сервер не хранит сессию. Каждый запрос сам несёт токен. Легко масштабировать.
20. **Как проверяется токен без базы данных?** — Пересчитывается подпись секретом и проверяются `exp` и `iss`. База не нужна, поэтому быстро.

---

## 12. Перед защитой (чек-лист)

```bash
docker compose up -d          # Postgres на 5432 (сначала останови локальный Postgres 17!)
./mvnw -pl onboarding-app -am spring-boot:run   # профиль dev по умолчанию
open http://localhost:8080/   # страница
```
- Порт **5432** занят локальным PostgreSQL 17 → либо остановить его, либо поменять порт в `docker-compose.yml` и в `application-dev.yaml`.
- Docker Desktop должен быть запущен.
- Показать по порядку (путь проверяющего): неверный пароль → 401 · вход aliya → create → start → complete 403 (статус не изменился) · logout → вход nurlan → complete 200 DONE · logout → read → 401.
- Показать: `mvn verify` зелёный (63 теста), Swagger `/swagger-ui.html`, коллекцию Postman в Runner.
