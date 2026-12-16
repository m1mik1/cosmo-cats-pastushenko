# Лабораторна 4.1, блок 1: Bearer JWT

Keycloak видає короткоживучий access token. Spring Boot перевіряє підпис RS256 через JWKS, видавця (`iss`), отримувача (`aud=cosmo-api`) та строк дії (`exp`). Приватного ключа Keycloak у застосунку немає. Клієнт передає токен у заголовку `Authorization: Bearer …` для кожного запиту. Автентифікація не використовує cookie або HTTP-сесію.

| Запит | Необхідний scope | Без токена / недійсний токен | Дійсний токен без потрібного scope |
| --- | --- | --- | --- |
| GET, HEAD до /api/** | market.read | 401 | 403 |
| POST, PUT, DELETE до /api/** | market.write | 401 | 403 |

## Локальний запуск (IntelliJ, macOS)

Потрібні Java 21, Docker Compose і запущений Docker Desktop. Усі команди нижче виконуються **у вкладеній теці** з `compose.yaml` та `gradlew`.

У першому терміналі один раз створи секрет на час цієї демонстрації та підніми PostgreSQL і Keycloak:

```bash
export COSMO_CLIENT_SECRET="$(openssl rand -hex 32)"
docker compose --profile security up -d postgres keycloak
docker compose logs -f keycloak
```

Дочекайся повідомлення Keycloak про запуск і натисни Ctrl+C: це закриє перегляд логів, контейнери продовжать працювати. Не закривай цей термінал: у ньому залишився секрет. Якщо відкрив новий термінал і створив інший секрет, виконай `docker compose --profile security up -d --force-recreate keycloak`: одноразовий realm імпортується при створенні контейнера. Том PostgreSQL при цьому зберігається.

У другому терміналі, у тій самій теці, запусти застосунок:

```bash
bash gradlew bootRun
```

## Перевірка прав

Повернись у **перший** термінал. Ця функція отримує токен і не друкує його, якщо результат зберегти у змінну. Для розбору JSON потрібен Python 3.

```bash
cosmo_token() {
  curl -fsS http://localhost:18080/realms/cosmo/protocol/openid-connect/token \
    --data-urlencode grant_type=client_credentials \
    --data-urlencode client_id=cosmo-cli \
    --data-urlencode "client_secret=$COSMO_CLIENT_SECRET" \
    --data-urlencode "scope=$1" |
    python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])'
}
READ_TOKEN="$(cosmo_token market.read)"
WRITE_TOKEN="$(cosmo_token 'market.read market.write')"
```

Виконай послідовно. Перші три команди не змінюють даних. Четверта створює категорію з унікальною для поточного часу назвою.

```bash
curl -si http://localhost:8080/api/products
# 401, WWW-Authenticate: Bearer

curl -si -H "Authorization: Bearer $READ_TOKEN" http://localhost:8080/api/products
# 200

curl -si -X POST http://localhost:8080/api/categories \
  -H "Authorization: Bearer $READ_TOKEN" -H 'Content-Type: application/json' -d '{"name":"Demo"}'
# 403

curl -si -X POST http://localhost:8080/api/categories \
  -H "Authorization: Bearer $WRITE_TOKEN" -H 'Content-Type: application/json' \
  -d "{\"name\":\"Demo-$(date +%s)\"}"
# 201, Location: /api/categories/{id}
```

Токен діє 5 хвилин. Якщо строк минув, знову виклич `cosmo_token`. Щоб використати існуючі файли `.http` в IntelliJ, у тому ж терміналі запиши токен у локальне середовище:

```bash
(umask 077; printf '{"local":{"cosmoAccessToken":"%s"}}\n' "$WRITE_TOKEN" > http-client.private.env.json)
```

У редакторі `.http` обери **Run with → local**. Файл із токеном відкидається Git; після оновлення токена повтори команду.

## Перевірка змін

```bash
bash gradlew test --tests '*BearerSecurityTest'
bash gradlew clean build
```

Першій команді не потрібен Docker: тести створюють тимчасову пару ключів та публікують лише відкритий ключ у локальному JWKS. Вони проходять через справжній декодер і фільтри. Повній збірці потрібен Docker для PostgreSQL у Testcontainers. Старі MVC-тести використовують `@WithMockUser`, а наскрізні HTTP-тести отримують підписані токени тестового видавця.

Для іншого провайдера задай `COSMO_ISSUER_URI`, `COSMO_JWKS_URI`, `COSMO_AUDIENCE`. HTTP, `start-dev` і сервісний клієнт із доступом на запис призначені для локальної демонстрації. У блоці 1 реалізована базова частина завдання; фільтра API Key або входу через GitHub тут ще немає.
