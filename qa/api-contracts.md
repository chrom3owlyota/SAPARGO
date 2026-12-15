# Запуск API и данные для QA

Команды для macOS и Linux выполняются из корня репозитория. Для Windows команды PowerShell, настройка Java и PostgreSQL приведены в [docs/local-run.md](../docs/local-run.md#без-docker). Интерактивный каталог методов и схем запущенной версии открывается на `/swagger-ui.html`, JSON — на `/v3/api-docs`. Общие правила API и бизнес-правила: [docs/api.md](../docs/api.md) и [docs/orders.md](../docs/orders.md).

## Запуск приложения

**Docker Compose.** Выполните `docker compose up -d --build`, затем `docker compose ps -a`. Когда `db` и `app` стали `healthy`, откройте `http://localhost:18080/swagger-ui.html`. Фронтенд уже включён в образ. `docker compose logs --tail=100 app` показывает ошибки старта, `docker compose down` останавливает приложение с сохранением данных.

**Spring и React отдельно.** Нужны JDK 17, PostgreSQL 18 и Node.js 24. Создайте локальную базу приложения с владельцем `sapargo` по [инструкции проекта](../docs/local-run.md#без-docker). В Bash задайте параметры подключения и запустите Spring:

```bash
export DB_URL=jdbc:postgresql://127.0.0.1:5432/sapargo
export DB_USERNAME=sapargo
read -rs -p 'Пароль роли sapargo: ' DB_PASSWORD && export DB_PASSWORD
echo
npm ci --prefix frontend
npm run build --prefix frontend
./mvnw spring-boot:run
```

Swagger будет доступен на `http://localhost:8080/swagger-ui.html`. Для разработки React во втором терминале выполните `npm run dev --prefix frontend` и откройте `http://127.0.0.1:5173`. Запросы `/api` идут через прокси Vite к Spring на 8080. Работайте с одной вкладкой и одним адресом хоста, чтобы сохранить сессию.

## Данные и роли

| Окружение | Что доступно |
| --- | --- |
| Новая база, обычный запуск (профиль `demo`) или Compose (`mentor`) | `client1@demo.test`, `client2@demo.test`, `driver1@demo.test` и `driver2@demo.test`. Пароль `qwer`. Даты демо-перевозок привязаны к первому заполнению. Перезапуск их не сдвигает. |
| Демо-дамп в отдельной базе `sapargo_qa` | Включает администратора `admin@demo.test`, клиентов, водителей и историю заказов. Пароль локального дампа `qwer`. [Восстановление и состав снимка](README.md). Старые фотографии требуют файлов из хранилища. |
| Автоматические тесты | Чистая база PostgreSQL. Liquibase создаёт схему, тесты сами создают записи и подключают свои SQL-фикстуры. Дамп QA и демонстрационные аккаунты вручную загружать не требуется. |

Гостю доступны поиск и публичные подробности. Клиенту для подачи заявки нужен телефон. Водителю для предложения нужны телефон и подходящий автомобиль. Для административного API нужна роль `ADMIN`. В свежем демо её можно назначить локальной учётке по разделу [«Первый администратор»](../docs/local-run.md#первый-администратор). Просмотр чата администратором дополнительно требует жалобу по этому заказу в статусе `IN_REVIEW` и параметр `reason`.

## Автоматические проверки

Соберите React перед полным прогоном, поскольку Java-тесты проверяют также ресурсы внутри приложения. Из каталога проекта:

```bash
npm ci --prefix frontend
npm run format:check --prefix frontend
npm run check --prefix frontend
npm run test:admin-ui --prefix frontend
npm run test:chat-ui --prefix frontend
npm run build --prefix frontend
```

`format:check` проверяет оформление исходников и может сообщить о существующих отклонениях. Это отдельный результат от сборки и функциональных тестов; не форматируйте весь проект только ради проверки API.

Для Maven используйте отдельную **новую** базу. Пример для Bash и PostgreSQL на порту 5432. Укажите существующие роли: у `PG_ADMIN` должно быть право `CREATEDB` и возможность назначить указанного владельца. Пароль `DB_USERNAME` — тот, который вы установили для этой роли. Подключение `createdb` при необходимости запросит пароль `PG_ADMIN`.

```bash
(
  set -eu
  PG_ADMIN=postgres
  export DB_USERNAME=sapargo
  test_db="sapargo_contract_$(date +%Y%m%d%H%M%S)_$$"
  createdb -h 127.0.0.1 -U "$PG_ADMIN" --owner="$DB_USERNAME" "$test_db"
  export DB_URL="jdbc:postgresql://127.0.0.1:5432/$test_db"
  read -rs -p "Пароль $DB_USERNAME: " DB_PASSWORD
  echo
  export DB_PASSWORD
  unset SPRING_PROFILES_ACTIVE
  echo "Тестовая база: $test_db"
  ./mvnw clean verify
)
```

Подоболочка сохраняет настройки обычного приложения в родительском терминале. При ошибке создания базы выполнение прервётся. Для запуска только затронутых классов замените последнюю команду на `./mvnw -Dtest=OpenApiIntegrationTest,ComplaintIntegrationTest,AdminDriverBalanceIntegrationTest test`. Отчёты находятся в `target/surefire-reports/`, собранный JAR — в `target/`. После проверки владелец может удалить созданную тестовую базу по выведенному имени.

## Примеры запросов

Следующий пример требует Bash, `curl` и `jq`. Используйте локальный Compose с демонстрационными данными. При запуске Spring через Maven замените порт на 8080. Cookie хранятся во временном файле. Имя CSRF-заголовка и его значение берутся из ответа сервера в той же сессии.

```bash
(
  set -eu
  base=http://localhost:18080
  jar=$(mktemp)
  trap 'rm -f "$jar"' EXIT
  api() { curl -sS -b "$jar" -c "$jar" "$@"; }
  token_header() {
    api --fail "$base/api/csrf" | jq -er '.headerName + ": " + .token'
  }
  api --fail "$base/api/trips?mode=passenger&page=0&size=2" | jq '{totalElements, items}'
  api --fail -o /dev/null -w 'Вход: %{http_code}\n' -H "$(token_header)" \
    --data-urlencode 'email=client1@demo.test' --data-urlencode 'password=qwer' "$base/api/auth/login"
  api --fail "$base/api/account" | jq '{email,roles,language}'
  api --fail "$base/api/complaints/orders?page=0&size=5" | jq '{totalElements,items}'
  api --fail "$base/api/notifications/unread-count" | jq .
  api --fail -o /dev/null -w 'Выход: %{http_code}\n' -X POST -H "$(token_header)" "$base/api/auth/logout"
)
```

Вход и выход возвращают 204 с пустым телом. Для изменений после входа берите свежий токен. Список доступных для жалобы заказов может быть пустым. Чтобы получить запись, используйте согласованный заказ одного из двух участников либо восстановленный дамп.

Для подачи жалобы в Swagger выберите `POST /api/complaints`. Подставьте `type` и `id` **одной строки** из `GET /api/complaints/orders` вместо примера ниже. Успех — 201, в ответе есть `id` жалобы и `status=NEW`. Повтор при открытой жалобе — 409 `complaint_already_open`.

```json
{"orderType":"FREE_TRANSPORT","orderId":"<UUID заказа>","reason":"PAYMENT","description":"Сумма отличается от согласованной"}
```

## Контракты, важные для проверки

| Сценарий | Наблюдаемое поведение | Автоматическая проверка |
| --- | --- | --- |
| Сессия и CSRF | У гостя `GET /api/account` даёт 401. Изменения требуют CSRF даже на входе. | `OpenApiIntegrationTest` |
| Жалоба | JSON и multipart с JSON-частью `complaint` возвращают 400 `validation_failed` и одинаковые ключи `fieldErrors`. Автор жалобы не может взять её на рассмотрение. | `ComplaintIntegrationTest` |
| Деньги | Первое пополнение — 201, повтор с той же суммой по тому же водителю и типу — 200. Повтор ключа для другого водителя или типа — 409 `request_id_reused`. | `AdminDriverBalanceIntegrationTest`, `AdminDriverBalanceConcurrencyTest` |
| Чат и уведомления | Повтор отправки с исходным `clientMessageId` не создаёт второго сообщения. Повторное чтение своего уведомления не уменьшает счётчик дважды. | `ChatIntegrationTest`, `NotificationIntegrationTest` |
| Перевозки | При завершении самостоятельной посылки API возвращает принятое предложение. Для заявки пассажира ответом служит сама заявка. | `ParcelOfferIntegrationTest`, `RideOfferIntegrationTest` |

**Вопрос для ревью.** При повторном `requestId` финансовый сервис сверяет водителя, тип операции и сумму. Если передать другое основание или другую ссылку на исправляемую операцию при совпадении этих трёх полей, вернётся первоначальная операция. Нужно ли считать изменение основания или ссылки конфликтом 409? До решения команды QA может воспроизводить поведение из раздела 31 справочника.

