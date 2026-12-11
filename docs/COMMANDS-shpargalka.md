# Шпаргалка · Команды проекта Onboarding

Все команды запускаются из папки проекта:

```bash
cd ~/IdeaProjects/SoloCoopDev
```

---

## 1. Docker Compose — весь проект одной командой

| Команда | Для чего |
|---|---|
| `docker compose up -d --build` | **поднять всё**: база, приложение, фронтенд, pgAdmin (`--build` пересобирает образы после правок кода) |
| `docker compose up -d` | поднять без пересборки (быстрее, если код не менялся) |
| `docker compose ps` | статус контейнеров: должно быть 4 × `healthy` |
| `docker compose logs -f app` | смотреть лог Spring Boot вживую (`Ctrl+C` — выйти) |
| `docker compose logs db` | лог PostgreSQL (также `frontend`, `pgadmin`) |
| `docker compose restart app` | перезапустить только приложение |
| `docker compose stop` | остановить, контейнеры остаются |
| `docker compose down` | остановить и удалить контейнеры, **данные в базе остаются** |
| `docker compose down -v` | остановить и **стереть базу** (том `pgdata`) — чистый старт |
| `docker compose up -d db` | поднять **только базу** (для запуска приложения из IntelliJ) |
| `APP_PORT=8081 docker compose up -d` | если порт 8080 занят (также `FRONTEND_PORT`, `PGADMIN_PORT`, `DB_PORT`) |

Docker Desktop должен быть запущен: `open -a Docker`.

### Адреса после запуска

| Что | Адрес |
|---|---|
| Сайт (через nginx) | http://localhost:3000 |
| Приложение напрямую | http://localhost:8080 (или 8081) |
| Swagger (документация API) | http://localhost:8080/swagger-ui.html |
| Health | http://localhost:8080/actuator/health |
| pgAdmin (база визуально) | http://localhost:5050 |
| PostgreSQL | `localhost:5433`, db/user/password `css` |

### Пользователи (только dev)

| Логин | Пароль | Роль |
|---|---|---|
| `aliya` | `manager-dev` | MANAGER |
| `nurlan` | `hr-dev` | HR |

---

## 2. Maven Wrapper — сборка и тесты (`./mvnw`, Maven ставить не нужно)

| Команда | Для чего |
|---|---|
| `./mvnw verify` | **все 63 теста** + сборка (нужна база: `docker compose up -d db`) |
| `./mvnw -q verify` | то же, но тихо (только ошибки) |
| `./mvnw test -Dtest=SecurityRulesTest` | один тестовый класс |
| `./mvnw test -Dtest=SecurityRulesTest#managerOnCompleteIs403AndServiceNotCalled` | один тест |
| `./mvnw -pl onboarding-app -am spring-boot:run` | запустить приложение без Docker (профиль dev, база на 5433) |
| `./mvnw package -DskipTests` | собрать jar в `target/` без тестов |
| `./mvnw clean` | удалить `target/` |

Если ругается на Java: `export JAVA_HOME=$(/usr/libexec/java_home -v 21)`.

---

## 3. База данных

| Команда | Для чего |
|---|---|
| `open http://localhost:5050` | pgAdmin: CSS-3008 → Onboarding (css) → Databases → css → Schemas → public → Tables |
| `docker compose exec db psql -U css -d css` | консоль SQL внутри контейнера |

Внутри `psql`:

| Команда | Для чего |
|---|---|
| `\dt` | список таблиц |
| `\d onboarding` | колонки таблицы |
| `SELECT business_key, status, title FROM onboarding;` | все записи |
| `SELECT version, description, success FROM flyway_schema_history;` | какие миграции выполнены |
| `DELETE FROM onboarding;` | очистить записи (схему не трогает) |
| `\q` | выйти |

Одной строкой, без входа в psql:
```bash
docker compose exec -T db psql -U css -d css -c "SELECT business_key, status FROM onboarding;"
```

---

## 4. curl — проверить API из терминала

```bash
# health (без токена)
curl -i localhost:8080/actuator/health

# логин → сохранить токен в переменную
TOKEN=$(curl -s -H 'Content-Type: application/json' \
  -d '{"username":"nurlan","password":"hr-dev"}' \
  localhost:8080/api/v1/auth/login | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')

# кто я
curl -i -H "Authorization: Bearer $TOKEN" localhost:8080/api/me

# создать onboarding → 201 + Location
curl -i -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"businessKey":"OB-7","title":"New hire Alex"}' localhost:8080/api/v1/onboardings

# прочитать / start / complete (подставить UUID из ответа)
curl -i -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/onboardings/<uuid>
curl -i -X POST -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/onboardings/<uuid>/start
curl -i -X POST -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/onboardings/<uuid>/complete

# без токена → 401
curl -i localhost:8080/api/me
```

---

## 5. Postman

| Действие | Как |
|---|---|
| Импорт коллекции | Postman → **Import** → `postman/Onboarding-Lab5.postman_collection.json` |
| Прогнать всё | на коллекции → **Run** → **Run collection** (20 запросов, все зелёные) |
| Токен руками | вкладка **Authorization** → **Bearer Token** → вставить `accessToken` |
| Другой порт | переменные коллекции → `baseUrl` = `http://localhost:8081` |

---

## 6. Git

| Команда | Для чего |
|---|---|
| `git status` | что изменено |
| `git branch` | список веток, `*` — текущая |
| `git checkout lab6-docker-ci` | переключиться на ветку лабы |
| `git log --oneline -5` | последние коммиты |
| `git diff` | что поменялось в файлах |
| `git add <файл>` и `git commit -m "..."` | закоммитить |
| `git push -u origin <ветка>` | отправить ветку на GitHub (тогда запустится CI) |
| `gh pr list` | открытые pull request-ы |
| `gh pr checks` | статус GitHub Actions для PR текущей ветки |
| `gh run list` | последние запуски CI |
| `gh run view --log-failed` | лог упавшего шага CI |

Ветки по лабам: `lab3-jpa-flyway` → `lab4-rest-config` → `lab5-security` → `lab6-docker-ci` (каждая сделана поверх предыдущей).

---

## 7. Если что-то не работает

| Проблема | Команда / решение |
|---|---|
| `port is already allocated` / занят порт | `lsof -nP -iTCP:8080 -sTCP:LISTEN` — кто занял; или `APP_PORT=8081 docker compose up -d` |
| Docker не отвечает | `open -a Docker`, подождать ~10 секунд |
| Контейнер `unhealthy` | `docker compose logs app` (или `db`, `frontend`, `pgadmin`) |
| Тесты не видят базу (`Connection refused`) | `docker compose up -d db`, база на **5433** |
| Нужна чистая база | `docker compose down -v && docker compose up -d --build` |
| Flyway `checksum mismatch` | V1 менять нельзя; вернуть файл или сделать `V2__...sql`; для учебной базы — `down -v` |
| Старый код в контейнере | `docker compose up -d --build` (без `--build` образ не пересобирается) |
| Java не та | `export JAVA_HOME=$(/usr/libexec/java_home -v 21)` |
| Открыть проект в IntelliJ | `open -a "IntelliJ IDEA" ~/IdeaProjects/SoloCoopDev` |

---

## 8. Порядок на защите

```bash
open -a Docker                       # 1. Docker
docker compose up -d --build         # 2. всё одной командой
docker compose ps                    # 3. 4 × healthy
open http://localhost:3000           # 4. сайт: aliya → create → start → complete 403 → nurlan → complete 200
open http://localhost:5050           # 5. pgAdmin: показать строку в onboarding и flyway_schema_history
./mvnw verify                        # 6. 63 теста зелёные
```

Потом: Postman → Run collection (20 зелёных), GitHub → вкладка **Actions** (зелёный CI).
