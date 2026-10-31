# SaparGO

Транспортный маркетплейс для Кыргызстана: пассажирские поездки, посылки и грузовые перевозки. Интерфейс на русском и кыргызском языках.

## Запуск для ментора через Docker

Нужны Git и запущенный Docker Desktop в режиме Linux-контейнеров. Для Linux без Docker Desktop установить Docker Engine с Compose и Buildx. Java, Maven и PostgreSQL на компьютере для этого способа не нужны. При первой сборке нужен интернет для загрузки образов и зависимостей.

Первый запуск из папки, где ещё нет каталога `SAPARGO`, — две команды:

```powershell
git clone https://github.com/chrom3owlyota/SAPARGO.git SAPARGO
docker compose -f SAPARGO/compose.yaml up -d --build
```

Если репозиторий уже скачан, из его корня достаточно `docker compose up -d --build`. Если в системе доступна только команда `docker-compose`, использовать её вместо `docker compose` во всех примерах.

После запуска открыть [localhost:18080](http://localhost:18080/). Первое создание таблиц занимает некоторое время. Готовность можно проверить командой `docker compose ps -a` из корня репозитория: у `app` и `db` должен быть статус `healthy`, у `credentials` — `Exited (0)`.

Пароль PostgreSQL создаётся автоматически и сохраняется в отдельном Docker-томе. Для базы данных файл `.env` заполнять не нужно; он нужен только для отправки писем (см. «Отправка писем: восстановление пароля»). Приложение доступно только на этом компьютере; порт базы данных наружу не опубликован. Для поиска новых адресов и построения маршрутов нужен интернет.

### Тестовые учётки и объявления

Пароль всех четырёх демонстрационных учёток — **`qwer`**. Логин — email:

| Логин | Учётка |
| --- | --- |
| `driver1@demo.test` | Водитель 1, Toyota Camry |
| `driver2@demo.test` | Водитель 2, Hyundai Porter |
| `client1@demo.test` | Клиент 1 |
| `client2@demo.test` | Клиент 2 |

В базе появляются три поездки, две заявки пассажиров, два объявления о грузах и два объявления о посылках. Маршруты включают Бишкек, Ош, Чолпон-Ату, Каракол и Токмок. Даты назначаются на 7, 14 и 21 день вперёд от первого заполнения базы по времени Бишкека. Телефоны и номера машин демонстрационные.

Для проверки обработки откликов уже подготовлены:

- заявка `client1` на место в поездке `driver1` Бишкек → Чолпон-Ата;
- заявка `client2` на отправку посылки в поездке `driver2` Бишкек → Каракол, ожидающая предложения цены;
- предложение `driver2` перевезти мебель `client1` из Бишкека в Токмок за 2800 сомов.

Учётки и записи добавляет Liquibase однократно через профиль `mentor`, включённый в `compose.yaml`. При перезапуске объявления не дублируются, даты не сдвигаются, пароли и внесённые пользователем изменения не сбрасываются. Если Docker-база уже содержит созданные вручную записи, демоданные добавляются к ним. При обычном запуске без профиля `mentor` демонстрационное заполнение не выполняется.

### Свободный транспорт для демонстрации

Профиль `mentor` также добавляет пять объявлений свободного транспорта и пять запросов. Используются те же четыре учётки с паролем `qwer`.

| Где смотреть | Что подготовлено |
| --- | --- |
| Поиск и главная | Toyota Camry, Бишкек → Чолпон-Ата, 2500 сом за рейс; Porter по Бишкеку, 800 сом в час; Porter по Токмоку, договорная цена |
| `driver1`, «Мои → Заявки и предложения → Активные» | Два ожидающих запроса на маршрут Бишкек → Чолпон-Ата. Можно принять один и показать закрытие второго |
| `driver2` и `client1`, «Мои → Заявки и предложения → Активные» | Принятый заказ Бишкек → Токмок, контакты уже доступны |
| `driver1` и `client2`, «Мои → Заявки и предложения → Завершённые» | Завершённая перевозка Бишкек → Кант |
| `client2`, «Мои → Заявки и предложения → Завершённые» | Закрытый запрос на Бишкек → Токмок после выбора другого клиента |

Чтобы показать пустую форму запроса, войти как `client1` и открыть свободный Porter по Бишкеку. Для показа формы публикации войти как водитель и нажать «Мой транспорт свободен»; отправлять форму не обязательно.

Действующие объявления доступны до вечера седьмого дня после загрузки, ожидающие запросы назначены на следующий день. Даты считаются по Бишкеку. При перезапуске записи не создаются повторно, принятые и завершённые заказы не сбрасываются.

При запуске из IntelliJ IDEA выбрать `Run → Edit Configurations → SapargoApplication`, в поле `Active profiles` указать `mentor` и перезапустить приложение. Если поле скрыто, включить его через `Modify options`. Для конфигурации типа `Application` добавить `--spring.profiles.active=mentor` в `Program arguments`. Настройки подключения к своей базе остаются прежними. После появления данных профиль можно убрать: записи останутся в базе.

### Обновление и остановка

Для обновления из корня репозитория на ветке `main`:

```powershell
git pull --ff-only
docker compose up -d --build
```

Остановка с сохранением базы и пароля:

```powershell
docker compose down
```

Следующий запуск — `docker compose up -d --build`. Не добавлять `-v` к `down`, если данные нужны: этот флаг удаляет тома с базой и паролем.

Логи приложения: `docker compose logs --tail=100 app`. В образе Maven собирает приложение с пропуском выполнения тестов; запуск Java- и браузерных тестов описан ниже.

## Отправка писем: восстановление пароля

Ссылка «Забыли пароль?» на странице входа отправляет письмо со ссылкой для смены пароля. Письма уходят через Gmail SMTP. Без настройки приложение работает как обычно, но письма не отправляются: в логе появляется предупреждение без email, ссылки и паролей.

### Подготовка почтового ящика Gmail

1. Включить двухэтапную аутентификацию в аккаунте Google.
2. Открыть «Аккаунт Google → Безопасность → Пароли приложений», создать пароль приложения для SaparGo.
3. Скопировать 16 символов без пробелов. Обычный пароль от Gmail не подойдёт.

### Переменные окружения

| Переменная | Значение | Обязательна |
| --- | --- | --- |
| `MAIL_USERNAME` | Адрес Gmail, с которого уходят письма | Да |
| `MAIL_PASSWORD` | Пароль приложения Gmail | Да |
| `MAIL_FROM` | Адрес отправителя, если отличается от `MAIL_USERNAME` | Нет |
| `APP_URL` | Адрес приложения для ссылки в письме. По умолчанию `http://localhost:8080`, в Docker — `http://localhost:18080` | Нет |
| `MAIL_HOST`, `MAIL_PORT` | SMTP-сервер, по умолчанию `smtp.gmail.com` и `587` | Нет |

Пароли и адреса почты не записывать в `application.yaml`, `compose.yaml` и другие файлы репозитория.

### Запуск через Docker

В корне репозитория создать файл `.env` (он уже в `.gitignore` и не попадёт в Git):

```text
MAIL_USERNAME=your.address@gmail.com
MAIL_PASSWORD=xxxxxxxxxxxxxxxx
```

Затем `docker compose up -d --build`. Compose передаёт эти значения в контейнер `app`.

### Запуск в PowerShell и IntelliJ IDEA

В PowerShell перед запуском:

```powershell
$env:MAIL_USERNAME = "your.address@gmail.com"
$env:MAIL_PASSWORD = "xxxxxxxxxxxxxxxx"
```

В IntelliJ IDEA добавить эти переменные в `Run → Edit Configurations → SapargoApplication → Environment variables` через `;` рядом с `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.

### Правила восстановления

- Ссылка действует 30 минут и срабатывает один раз. Открытие ссылки без отправки формы её не расходует.
- Ответ на запрос одинаковый для существующего и неизвестного email.
- Сервер принимает не больше одного запроса в минуту на один email.
- После смены пароля все сессии аккаунта завершаются, а все выданные ранее ссылки перестают работать.

## Требования для запуска без Docker

- JDK 17 и PostgreSQL 18.
- Maven запускается через Wrapper из репозитория.
- Node.js 22+ нужен только для браузерных тестов и записи демонстрации.
- Для поиска адресов и маршрутов нужен интернет.

Сервер: Spring Boot, Spring Security, Spring Data JPA, Liquibase. Интерфейс: HTML, CSS, JavaScript, UIkit и Leaflet.

## Подготовка проекта

```powershell
git clone https://github.com/chrom3owlyota/SAPARGO.git
Set-Location SAPARGO
.\mvnw.cmd -v
```

В выводе Maven должна быть Java 17. В IntelliJ IDEA открыть `pom.xml` как Maven-проект и выбрать JDK 17 для проекта и Maven Runner. В терминале проверить `java -version`; при необходимости настроить `JAVA_HOME` и `PATH` на установленную JDK 17, затем открыть новый терминал.

Ниже `C:\work\SAPARGO` — пример пути. Заменить его на свой путь к проекту.

## База данных

Для первой настройки подключиться к PostgreSQL под администратором:

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -U postgres -d postgres
```

Если PostgreSQL установлен в другой папке, изменить путь. Создать роль и базы, если их ещё нет:

```sql
CREATE USER sapargo;
```

Задать пароль этой роли в `psql`:

```text
\password sapargo
```

```sql
CREATE DATABASE sapargo OWNER sapargo;
CREATE DATABASE sapargo_test OWNER sapargo;
```

Выход из `psql` — `\q`. `sapargo` используется для разработки, `sapargo_test` — для тестов. Таблицы создаёт Liquibase при запуске; Hibernate проверяет их соответствие моделям.

| Переменная | Значение по умолчанию |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/sapargo` |
| `DB_USERNAME` | `sapargo` |
| `DB_PASSWORD` | Обязательный пароль локальной роли PostgreSQL |

## Запуск в PowerShell

```powershell
Set-Location "C:\work\SAPARGO"
$env:DB_URL = "jdbc:postgresql://localhost:5432/sapargo"
$env:DB_USERNAME = "sapargo"
$dbSecret = Read-Host "Пароль пользователя sapargo" -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", $dbSecret).Password
$dbSecret.Dispose()
Remove-Variable dbSecret
.\mvnw.cmd spring-boot:run
```

После `Started SapargoApplication` открыть [localhost:8080](http://localhost:8080/). Остановка — `Ctrl+C`.

Переменные `$env:...` действуют только в текущем терминале. В новом окне их нужно задать снова.

## Запуск из IntelliJ IDEA

В `Run → Edit Configurations` выбрать `SapargoApplication` с главным классом `kg.attractor.sapargo.SapargoApplication` и JDK 17. В `Environment variables` задать `DB_URL`, `DB_USERNAME` и `DB_PASSWORD`.

Конфигурацию с паролем не сохранять через `Store as project file`. Перед запуском остановить другой экземпляр приложения на порту 8080.

## Сборка и тесты

Java-тесты используют настоящую PostgreSQL. Запускать их на отдельной тестовой базе:

```powershell
Set-Location "C:\work\SAPARGO"
$env:DB_URL = "jdbc:postgresql://localhost:5432/sapargo_test"
$env:DB_USERNAME = "sapargo"
$dbSecret = Read-Host "Пароль пользователя sapargo" -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", $dbSecret).Password
$dbSecret.Dispose()
Remove-Variable dbSecret
.\mvnw.cmd clean verify
```

JAR находится в `target/`, отчёты Java-тестов — в `target/surefire-reports/`. Для обычного запуска снова использовать настройки базы `sapargo`.

Браузерные проверки и запись видео запускаются отдельно: [инструкция Playwright](docs/browser-tests.md).

## Первый администратор

Раздел администратора открывается по адресу `/admin.html` только для аккаунта с ролью `ADMIN`. Отдельного пароля администратора нет и в репозитории он не хранится: администратор входит в свой обычный аккаунт через общую форму входа. Получить роль через регистрацию или профиль нельзя.

1. Зарегистрировать обычный аккаунт на сайте, например `admin@example.com`, или выбрать уже существующий.
2. Запустить приложение с переменной окружения `SAPARGO_ADMIN_EMAIL`, равной email этого аккаунта. При запуске аккаунту добавляется роль `ADMIN`, остальные роли сохраняются. Если аккаунт не найден, в логе появляется предупреждение, а приложение работает как обычно.
3. Выйти из аккаунта и войти снова: права сессии назначаются при входе. В меню аккаунта появится пункт «Администрирование».

PowerShell, вместе с переменными базы из раздела «Запуск в PowerShell»:

```powershell
$env:SAPARGO_ADMIN_EMAIL = "admin@example.com"
.\mvnw.cmd spring-boot:run
```

IntelliJ IDEA: добавить `SAPARGO_ADMIN_EMAIL=admin@example.com` в `Environment variables` конфигурации `SapargoApplication`.

Docker, из корня репозитория:

```powershell
$env:SAPARGO_ADMIN_EMAIL = "driver1@demo.test"
docker compose up -d --build
```

Роль хранится в базе в таблице `user_roles`, поэтому остаётся после перезапуска, и переменную после первого запуска можно убрать. Повторный запуск с той же переменной роль не дублирует. Если запуск приложения недоступен, ту же роль можно выдать через `psql`, подставив email:

```sql
INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r
WHERE lower(u.email) = lower('admin@example.com') AND r.role_name = 'ADMIN'
ON CONFLICT DO NOTHING;
```

## Документация

- [Функции и сценарии прототипа](docs/prototype.md)
- [API](docs/api.md) и [примеры регистрации](docs/account-auth.md)
- [Посылки и грузовые предложения](docs/offers.md)
- [Структура проекта](docs/structure.md) и [модель БД](docs/database-model.md)
- [Карта, поиск адресов и настройки сервисов](docs/maps.md)
- [Порядок работы с задачами](docs/team-workflow.md)
- [GitHub Issues](https://github.com/chrom3owlyota/SAPARGO/issues)

## Работа с ветками

Изменения выполняются в отдельной ветке и передаются через Pull Request. Перед слиянием проверить результат и описать его в задаче или PR. Применённые миграции не переписывать: изменения схемы оформлять новым changeset.
