# SaparGO

Транспортный маркетплейс для Кыргызстана: пассажирские поездки, посылки и грузовые перевозки. Интерфейс на русском и кыргызском языках. Сервер: Java 17, Spring Boot и PostgreSQL. Фронт: React, TypeScript, Vite, React Router, TanStack Query и Leaflet.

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

Vite добавляет хеш содержимого в имена стилей, скриптов и шрифтов. Spring разрешает длительное кэширование этих файлов. После обновления сборки браузер получает новые адреса. HTML и ответы API не кэшируются. Отдельная настройка кэша для сервера не нужна.

Для сервера `95.85.47.136` подготовлен `deploy/nginx.conf`: HTTPS, HTTP/2, сжатие общих файлов и перенаправление с HTTP. Конфигурация ожидает сертификат `/etc/letsencrypt/live/sapargo-ip/`, полученный через Certbot с webroot `/var/www/letsencrypt`. Путь проверки сертификата на порту 80 остаётся доступен для продления.

После копирования папки `deploy` на сервер выполнить из `/opt/sapargo`:

```bash
sed -i 's/\r$//' deploy/apply-nginx.sh
sudo bash deploy/apply-nginx.sh
curl --fail --silent --show-error -o /dev/null -w 'HTTP %{http_code}\n' https://95.85.47.136/
sudo /snap/bin/certbot renew --cert-name sapargo-ip --dry-run
```

Скрипт сохраняет предыдущую конфигурацию Nginx и восстанавливает её при ошибке проверки или перезагрузки. На другом сервере заменить IP, пути сертификата и адрес приложения в конфигурации. Закрытые ответы API не сжимаются и не кешируются.

Образ приложения собрать для `linux/amd64` на рабочем компьютере и перенести на сервер через `docker save` / `docker load`. В папку запуска скопировать оба Compose-файла. В `.env` записать `SAPARGO_IMAGE` с тегом загруженного образа, например `SAPARGO_IMAGE=sapargo:demo`.

На сервере из этой папки:

```bash
sudo docker compose -f compose.yaml -f compose.server.yaml config --quiet
sudo docker compose -f compose.yaml -f compose.server.yaml up -d --no-build
sudo docker compose -f compose.yaml -f compose.server.yaml ps -a
```

Проект называется `sapargo-demo` и использует отдельные тома с базой и паролем. Профиль `mentor` добавляет демонстрационные данные. У `app` и `db` ожидается статус `healthy`, у `credentials` — `Exited (0)`. Приложение слушает только `127.0.0.1:18080`; внешний доступ и HTTPS настраиваются через Nginx на сервере. PostgreSQL наружу не публикуется. Nginx должен сам задавать заголовки `X-Forwarded-For`, `X-Forwarded-Proto` и `Host`.

Подключаться к серверу под своим пользователем с `sudo`, например `ssh yan@95.85.47.136`. Для обновления загрузить новый образ, заменить тег в `.env` и выполнить `sudo docker compose -f compose.yaml -f compose.server.yaml up -d --no-deps --no-build --wait --wait-timeout 180 app`. Перед обновлением с миграциями сохранить резервную копию БД. Не менять имя проекта и не удалять тома: в них хранится история работы.

## Требования для запуска без Docker

- JDK 17 и PostgreSQL 18.
- Maven запускается через Wrapper из репозитория.
- Node.js 24 нужен для сборки и разработки React, а также браузерных проверок. В работающем Docker-контейнере Node.js не нужен.
- Для поиска адресов и маршрутов нужен интернет.

Исходники интерфейса находятся в `frontend/src`. Сборка создаётся в `frontend/dist` и включается Maven в JAR. Старого интерфейса в `src/main/resources/static` больше нет.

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

## Сборка интерфейса

Перед первым запуском без Docker выполнить из корня проекта:

```powershell
npm.cmd ci --prefix frontend
npm.cmd run build --prefix frontend
.\mvnw.cmd clean process-resources
```

Повторять сборку после обновления исходников фронта. После изменения `package-lock.json` сначала повторить `npm.cmd ci --prefix frontend`. `clean` убирает из `target` старые страницы и файлы предыдущей сборки.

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

Сначала собрать интерфейс по командам выше и обновить Maven-проект в IDEA. Обычный Run запускает Spring с React-сборкой на порту 8080. Maven-профиль `react` больше не требуется.

Конфигурацию с паролем не сохранять через `Store as project file`. Перед запуском остановить другой экземпляр приложения на порту 8080.

## Разработка интерфейса

При работающем Spring открыть второй терминал редактора и выполнить:

```powershell
npm.cmd run dev --prefix frontend
```

Открыть [127.0.0.1:5173](http://127.0.0.1:5173/). Vite обновляет страницы при правках, запросы `/api` передаёт Spring на порту 8080. Проверять вход и остальные действия в одной вкладке с этим адресом, не переключаясь между `localhost` и `127.0.0.1`.

## Сборка и тесты

Сначала собрать интерфейс по инструкции выше. Java-тесты используют настоящую PostgreSQL. Запускать их на отдельной тестовой базе:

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

Браузерные проверки запускаются отдельно: [инструкция Playwright](docs/browser-tests.md).

## Документация

- [Функции и сценарии прототипа](docs/prototype.md)
- [Подключение новых разделов к React](docs/frontend-connections.md)
- [API](docs/api.md) и [примеры регистрации](docs/account-auth.md)
- [Посылки и грузовые предложения](docs/offers.md)
- [Структура проекта](docs/structure.md) и [модель БД](docs/database-model.md)
- [Карта, поиск адресов и настройки сервисов](docs/maps.md)
- [Порядок работы с задачами](docs/team-workflow.md)
- [GitHub Issues](https://github.com/chrom3owlyota/SAPARGO/issues)

## Работа с ветками

Изменения выполняются в отдельной ветке и передаются через Pull Request. Перед слиянием проверить результат и описать его в задаче или PR. Применённые миграции не переписывать: изменения схемы оформлять новым changeset.
