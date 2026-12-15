# Локальный запуск

## Docker

Нужны Git и Docker Desktop в режиме Linux-контейнеров (на Linux - Docker Engine с Compose и Buildx). Java, Maven и PostgreSQL ставить не нужно. Для первой сборки нужен интернет.

```powershell
git clone https://github.com/chrom3owlyota/SAPARGO.git SAPARGO
docker compose -f SAPARGO/compose.yaml up -d --build
```

Если репозиторий уже скачан, из его корня хватит `docker compose up -d --build`. Если есть только `docker-compose`, использовать его.

Сайт откроется на [localhost:18080](http://localhost:18080/). Первый запуск создаёт таблицы, это занимает время. Проверить: `docker compose ps -a`, у `app` и `db` должно быть `healthy`, у `credentials` - `Exited (0)`.

Пароль PostgreSQL создаётся сам и хранится в отдельном томе, `.env` для базы не нужен. Порт базы наружу не открыт. Для поиска адресов и маршрутов нужен интернет.

Обновить:

```powershell
git pull --ff-only
docker compose up -d --build
```

Остановить с сохранением базы - `docker compose down`. Не добавлять `-v`, он удаляет тома с базой и паролем. Логи - `docker compose logs --tail=100 app`. Тесты в образе не запускаются.

## Демо-данные

Пароль всех четырёх учёток - `qwer`, логин - email:

| Логин | Учётка |
| --- | --- |
| `driver1@demo.test` | Водитель 1, Toyota Camry |
| `driver2@demo.test` | Водитель 2, Hyundai Porter |
| `client1@demo.test` | Клиент 1 |
| `client2@demo.test` | Клиент 2 |

В базе три поездки, две заявки пассажиров, два груза и две посылки по Бишкеку, Ошу, Чолпон-Ате, Караколу и Токмоку. Даты ставятся на 7, 14 и 21 день от первого заполнения по времени Бишкека. Уже есть:

- заявка `client1` на место в поездке `driver1` Бишкек - Чолпон-Ата;
- посылка `client2` в поездке `driver2` Бишкек - Каракол, ждёт предложения цены;
- предложение `driver2` перевезти мебель `client1` из Бишкека в Токмок за 2800 сом.

Свободный транспорт:

| Где смотреть | Что есть |
| --- | --- |
| Поиск и главная | Toyota Camry Бишкек - Чолпон-Ата, 2500 сом за рейс; Porter по Бишкеку, 800 сом в час; Porter по Токмоку, договорная цена |
| `driver1`, «Мои - Заявки и предложения - Активные» | Два запроса на Бишкек - Чолпон-Ата, можно принять один и показать закрытие второго |
| `driver2` и `client1`, «Мои - Заявки и предложения - Активные» | Принятый заказ Бишкек - Токмок с контактами |
| `driver1` и `client2`, «Мои - Заявки и предложения - Завершённые» | Завершённая перевозка Бишкек - Кант |
| `client2`, «Мои - Заявки и предложения - Завершённые» | Закрытый запрос на Бишкек - Токмок после выбора другого клиента |

Данные добавляет Liquibase один раз: при перезапуске ничего не дублируется и не сбрасывается. Без профиля включается `demo`, в Docker - `mentor`, заполнение у них одно. Без демо-данных - `SPRING_PROFILES_ACTIVE=prod`. Тесты используют профиль `test`.

## Без Docker

Нужны JDK 17, PostgreSQL 18 и Node.js 24. Maven запускается через Wrapper.

```powershell
git clone https://github.com/chrom3owlyota/SAPARGO.git
Set-Location SAPARGO
.\mvnw.cmd -v
```

В выводе должна быть Java 17. В IDEA открыть `pom.xml` как Maven-проект и выбрать JDK 17.

База. Подключиться под администратором PostgreSQL:

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -U postgres -d postgres
```

```sql
CREATE USER sapargo;
\password sapargo
CREATE DATABASE sapargo OWNER sapargo;
CREATE DATABASE sapargo_test OWNER sapargo;
```

`sapargo` для разработки, `sapargo_test` для тестов. Таблицы создаёт Liquibase при запуске.

| Переменная | По умолчанию |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/sapargo` |
| `DB_USERNAME` | `sapargo` |
| `DB_PASSWORD` | обязателен |

Интерфейс. Перед первым запуском и после правок фронта:

```powershell
npm.cmd ci --prefix frontend
npm.cmd run build --prefix frontend
.\mvnw.cmd clean process-resources
```

Сборка лежит в `frontend/dist` и попадает в JAR.

Запуск в PowerShell:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/sapargo"
$env:DB_USERNAME = "sapargo"
$dbSecret = Read-Host "Пароль пользователя sapargo" -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", $dbSecret).Password
.\mvnw.cmd spring-boot:run
```

После `Started SapargoApplication` открыть [localhost:8080](http://localhost:8080/). Переменные `$env:` живут только в текущем терминале.

В IDEA: `Run - Edit Configurations - SapargoApplication`, JDK 17, в `Environment variables` те же `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`. Конфигурацию с паролем не сохранять как project file.

Для разработки фронта при работающем Spring:

```powershell
npm.cmd run dev --prefix frontend
```

Открыть [127.0.0.1:5173](http://127.0.0.1:5173/), Vite проксирует `/api` на 8080. Не переключаться между `localhost` и `127.0.0.1` в одной сессии.

## Тесты

Java-тесты гонять на отдельной базе, в терминале с заданными `DB_USERNAME` и `DB_PASSWORD`:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/sapargo_test"
.\mvnw.cmd clean verify
```

Отчёты в `target/surefire-reports/`. Проверки интерфейса - скрипты `test:*` в `frontend/package.json`, например `npm.cmd run test:chat-ui --prefix frontend`. Что запускает CI, описано в [deploy.md](deploy.md). Запуск на macOS/Linux и запросы по ролям - в [qa/api-contracts.md](../qa/api-contracts.md).

## Письма для восстановления пароля

Письма уходят через Gmail SMTP. Без настройки всё работает, просто письма не отправляются, в логе будет предупреждение.

Для Gmail включить двухэтапную аутентификацию и создать пароль приложения («Аккаунт Google - Безопасность - Пароли приложений»), 16 символов без пробелов.

| Переменная | Что это | Обязательна |
| --- | --- | --- |
| `MAIL_USERNAME` | Gmail, с которого уходят письма | да |
| `MAIL_PASSWORD` | Пароль приложения | да |
| `MAIL_FROM` | Отправитель, если не `MAIL_USERNAME` | нет |
| `APP_URL` | Адрес сайта в ссылке. По умолчанию `http://localhost:8080`, в Docker - `http://localhost:18080` | нет |
| `MAIL_HOST`, `MAIL_PORT` | По умолчанию `smtp.gmail.com` и `587` | нет |

Для Docker положить их в `.env` в корне (он в `.gitignore`), для PowerShell и IDEA - в переменные окружения. Пароли в файлы репозитория не писать.

Ссылка действует 30 минут и один раз. Ответ одинаковый для известного и неизвестного email, не чаще раза в минуту на один email. После смены пароля все сессии завершаются.

## Первый администратор

Админка - `/admin.html`, только для роли `ADMIN`. Отдельного пароля нет, админ входит в свой обычный аккаунт.

1. Зарегистрировать аккаунт или взять существующий.
2. Запустить приложение с `SAPARGO_ADMIN_EMAIL=<email этого аккаунта>`. Роль добавится при старте, если аккаунт не найден - будет предупреждение в логе.
3. Выйти и войти снова, открыть `/admin.html`.

Роль хранится в `user_roles`, переменную потом можно убрать. Без запуска приложения роль можно выдать через `psql`:

```sql
INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r
WHERE lower(u.email) = lower('admin@example.com') AND r.role_name = 'ADMIN'
ON CONFLICT DO NOTHING;
```

## Демо жалоб и продвижения

С профилем `demo` и админом, например `SAPARGO_ADMIN_EMAIL=client2@demo.test`:

```powershell
node .\scripts\prepare-demo.mjs
```

Другой порт - адресом после имени скрипта: `node .\scripts\prepare-demo.mjs http://localhost:8081`. Работает только с локальным приложением. Если пароли демо-учёток меняли - `DEMO_DRIVER_PASSWORD` и `DEMO_CLIENT_PASSWORD`.

Скрипт готовит две поездки Бишкек - Токмок, жалобу с вложением и заявку на поднятие за 700 сом. Дальше в админке рассмотреть жалобу, в «Продвижении» активировать заявку и сравнить порядок карточек в поиске по ссылке из терминала.
