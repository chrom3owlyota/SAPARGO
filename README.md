# SaparGO

Транспортный маркетплейс для Кыргызстана: пассажирские поездки, посылки и грузовые перевозки. Интерфейс на русском и кыргызском языках.

## Локальный запуск через Docker

Нужны Git и запущенный Docker Desktop в режиме Linux-контейнеров. Для Linux без Docker Desktop установить Docker Engine с Compose и Buildx. Java, Maven и PostgreSQL на компьютере для этого способа не нужны. При первой сборке нужен интернет для загрузки образов и зависимостей.

Первый запуск из папки, где ещё нет каталога `SAPARGO`, — две команды:

```powershell
git clone https://github.com/chrom3owlyota/SAPARGO.git SAPARGO
docker compose -f SAPARGO/compose.yaml up -d --build
```

Если репозиторий уже скачан, из его корня достаточно `docker compose up -d --build`. Если в системе доступна только команда `docker-compose`, использовать её вместо `docker compose` во всех примерах.

После запуска открыть [localhost:18080](http://localhost:18080/). Первое создание таблиц занимает некоторое время. Готовность можно проверить командой `docker compose ps -a` из корня репозитория: у `app` и `db` должен быть статус `healthy`, у `credentials` — `Exited (0)`.

Пароль PostgreSQL создаётся автоматически и сохраняется в отдельном Docker-томе. Файл `.env` заполнять не нужно. Приложение доступно только на этом компьютере; порт базы данных наружу не опубликован. Для поиска новых адресов и построения маршрутов нужен интернет.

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

Учётки и записи добавляются автоматически при обычном запуске из редактора, через Maven или JAR: если профиль не указан, включается `demo`. В Docker сохранён профиль `mentor`; оба используют одно и то же заполнение базы.

Liquibase добавляет данные однократно. При перезапуске объявления не дублируются, даты не сдвигаются, изменённые пароли и история не сбрасываются. Данные добавляются в базу из `DB_URL`. Локальная PostgreSQL и PostgreSQL внутри Docker имеют разные базы; смена папки проекта сама по себе данные не переносит.

Для запуска без демонстрационного заполнения указать `SPRING_PROFILES_ACTIVE=prod`. Это не удаляет ранее добавленные данные. Автоматические тесты используют профиль по умолчанию `test` без демонстрационного заполнения.

### Свободный транспорт для демонстрации

Демонстрационное заполнение также добавляет пять объявлений свободного транспорта и пять запросов. Используются те же четыре учётки с паролем `qwer`.

| Где смотреть | Что подготовлено |
| --- | --- |
| Поиск и главная | Toyota Camry, Бишкек → Чолпон-Ата, 2500 сом за рейс; Porter по Бишкеку, 800 сом в час; Porter по Токмоку, договорная цена |
| `driver1`, «Мои → Заявки и предложения → Активные» | Два ожидающих запроса на маршрут Бишкек → Чолпон-Ата. Можно принять один и показать закрытие второго |
| `driver2` и `client1`, «Мои → Заявки и предложения → Активные» | Принятый заказ Бишкек → Токмок, контакты уже доступны |
| `driver1` и `client2`, «Мои → Заявки и предложения → Завершённые» | Завершённая перевозка Бишкек → Кант |
| `client2`, «Мои → Заявки и предложения → Завершённые» | Закрытый запрос на Бишкек → Токмок после выбора другого клиента |

Чтобы показать пустую форму запроса, войти как `client1` и открыть свободный Porter по Бишкеку. Для показа формы публикации войти как водитель и нажать «Мой транспорт свободен»; отправлять форму не обязательно.

Действующие объявления доступны до вечера седьмого дня после загрузки, ожидающие запросы назначены на следующий день. Даты считаются по Бишкеку. При перезапуске записи не создаются повторно, принятые и завершённые заказы не сбрасываются.

При запуске из IntelliJ IDEA достаточно обычных настроек `DB_URL`, `DB_USERNAME` и `DB_PASSWORD`. Поле `Active profiles` можно оставить пустым. Если в старой конфигурации уже указан `mentor`, она продолжит работать. В логе обычного запуска будет указан профиль по умолчанию `demo`.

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

## Демонстрационный сервер

Для сервера с 2 ГБ памяти используется `compose.server.yaml` вместе с основным `compose.yaml`. Контейнер приложения ограничен 1 ГБ, Java heap — 512 МБ, PostgreSQL — 512 МБ. После запуска проверить расход памяти через `docker stats --no-stream`. Это начальные настройки для небольшой демонстрации.

Образ приложения собрать для `linux/amd64` на рабочем компьютере и перенести на сервер через `docker save` / `docker load`. В папку запуска скопировать оба Compose-файла. В `.env` записать `SAPARGO_IMAGE` с тегом загруженного образа, например `SAPARGO_IMAGE=sapargo:demo`.

На сервере из этой папки:

```bash
docker compose -f compose.yaml -f compose.server.yaml config --quiet
docker compose -f compose.yaml -f compose.server.yaml up -d --no-build
docker compose -f compose.yaml -f compose.server.yaml ps -a
```

Проект называется `sapargo-demo` и использует отдельные тома с базой и паролем. Профиль `mentor` добавляет демонстрационные данные. У `app` и `db` ожидается статус `healthy`, у `credentials` — `Exited (0)`. Приложение слушает только `127.0.0.1:18080`; внешний доступ и HTTPS настраиваются через Nginx на сервере. PostgreSQL наружу не публикуется. Nginx должен сам задавать заголовки `X-Forwarded-For`, `X-Forwarded-Proto` и `Host`.

Для обновления загрузить новый образ, заменить тег в `.env` и повторить запуск с теми же двумя Compose-файлами. Перед обновлением с миграциями сохранить резервную копию БД. Не менять имя проекта и не удалять тома: в них хранится история работы.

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
