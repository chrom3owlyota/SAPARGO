# SAPARGO

Проект транспортного маркетплейса для Кыргызстана.

## Документация прототипа

- [Функции, экраны и правила первого прототипа](docs/prototype.md)
- [Задачи, ответственные и порядок работы](docs/team-workflow.md)
- [Адреса API, поля запросов и ответов](docs/api.md)
- [Структура кода и распределение классов](docs/structure.md)
- [Карта, поиск адресов и маршруты: сервисы, ограничения, настройка](docs/maps.md)
- [GitHub Issues](https://github.com/chrom3owlyota/SAPARGO/issues) - постановки, ежедневные записи о работе и результаты проверки

## Стек

| Компонент | Версия или назначение |
|---|---|
| Java | 17 |
| Spring Boot | 4.1.1 |
| Maven | Через Maven Wrapper, текущая версия 3.9.16 |
| PostgreSQL | 18 |
| Spring Web MVC | HTTP-запросы и контроллеры |
| Spring Data JPA / Hibernate | Работа с данными |
| PostgreSQL JDBC Driver | Подключение к PostgreSQL |
| Liquibase | Миграции базы данных |
| Spring Security | Аутентификация и права доступа |
| Validation | Проверка входящих данных |
| Lombok | Геттеры, сеттеры и конструкторы |
| JUnit / Mockito | Тестирование |
| Фронтенд прототипа | HTML, CSS и JavaScript; UIkit проверяется на первой мобильной странице |
| Языки прототипа | Русский и кыргызский |

## Текущее состояние

- Добавлен общий каркас: конфигурация доступа, CSRF и единый формат ошибок API.
- Добавлены начальная HTML-страница, общие стили и `js/api.js` для запросов к серверу.
- В `docs/api.md` описаны адреса, поля и ошибки для реализации задач #6–#12.
- Настроено подключение к PostgreSQL через переменные окружения.
- Есть шесть проверок web-слоя и один тест загрузки приложения с PostgreSQL.
- Регистрация, пользователи из БД, бизнес-логика, сущности и таблицы ещё не реализованы.
- Liquibase временно отключён: `spring.liquibase.enabled: false`.
- Hibernate не создаёт и не изменяет таблицы: `spring.jpa.hibernate.ddl-auto: none`.
- Миграции и JPA-модели добавляются в задаче #7.

## Структура проекта

Корневой пакет: `kg.attractor.sapargo`.

| Путь | Назначение |
|---|---|
| `src/main/java/kg/attractor/sapargo/SapargoApplication.java` | Запуск приложения |
| `src/main/java/kg/attractor/sapargo/config` | Конфигурация |
| `src/main/java/kg/attractor/sapargo/controller` | Контроллеры |
| `src/main/java/kg/attractor/sapargo/dto` | Объекты для передачи данных |
| `src/main/java/kg/attractor/sapargo/models` | Сущности базы данных |
| `src/main/java/kg/attractor/sapargo/repository` | Репозитории |
| `src/main/java/kg/attractor/sapargo/service` | Интерфейсы сервисов |
| `src/main/java/kg/attractor/sapargo/service/impl` | Реализации сервисов |
| `src/main/java/kg/attractor/sapargo/exception` | Исключения и их обработка |
| `src/main/resources/application.yaml` | Общая конфигурация |
| `src/main/resources/static` | HTML-страницы, CSS, JS и ресурсы интерфейса |
| `src/main/resources/db/changelog/changes` | Будущие миграции |
| `src/test/java` | Тесты |
| `src/test/resources` | Ресурсы тестов |

В пустых папках находятся `.gitkeep`, чтобы Git сохранял структуру. Когда в папке появляется содержимое, соответствующий `.gitkeep` можно удалить.

## Подготовка к запуску

Нужны JDK 17, Git и работающий PostgreSQL 18. Maven отдельно устанавливать не нужно: в проекте есть Wrapper. При первом запуске требуется доступ к загрузке Maven и зависимостей.

Клонирование:

```powershell
git clone https://github.com/chrom3owlyota/SAPARGO.git
cd SAPARGO
```

Открыть `pom.xml` как Maven-проект в IntelliJ IDEA. Для Project SDK, Maven Importer и Maven Runner выбрать JDK 17, для Maven использовать Wrapper.

В терминале из корня проекта проверить:

```powershell
.\mvnw.cmd -v
```

В выводе должна быть Java 17. Терминал использует своё окружение: выбор JDK в IDEA сам по себе не меняет `JAVA_HOME` терминала. При необходимости задать `JAVA_HOME` на установленную JDK 17.

## Локальная база данных

Каждый участник создаёт свою базу `sapargo` и пользователя `sapargo` на своём компьютере. Данные локальных баз между участниками не синхронизируются через Git.

Для стандартной установки PostgreSQL 18 на Windows открыть PowerShell и подключиться под администратором БД:

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -p 5432 -U postgres -d postgres
```

Ввести пароль пользователя `postgres`, заданный при установке PostgreSQL. Если PostgreSQL установлен в другом каталоге, указать свой путь к `psql.exe`.

Внутри `psql` выполнить по очереди:

```sql
CREATE USER sapargo;
```

Задать пароль пользователя приложения. Команда запросит его дважды:

```text
\password sapargo
```

Создать базу:

```sql
CREATE DATABASE sapargo OWNER sapargo;
```

Выйти в PowerShell:

```text
\q
```

Создание пользователя и базы выполняется один раз на компьютере. Если они уже созданы для SAPARGO, повторять этот блок не нужно.

## Настройки подключения

| Переменная | Значение |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/sapargo` по умолчанию |
| `DB_USERNAME` | `sapargo` по умолчанию |
| `DB_PASSWORD` | Пароль своего локального пользователя `sapargo`, обязательное значение |

Пароли и токены хранятся в локальном окружении или локальной конфигурации запуска IDEA. В README описываются имена настроек и примеры. При другом адресе или порте PostgreSQL изменить `DB_URL`.

## Сборка и запуск в PowerShell

В терминале из корня проекта задать переменные:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/sapargo"
$env:DB_USERNAME = "sapargo"
$dbSecret = Read-Host "Пароль пользователя sapargo" -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", $dbSecret).Password
$dbSecret.Dispose()
Remove-Variable dbSecret
```

Текст в кавычках у `Read-Host` - подпись запроса. Введите пароль своего пользователя `sapargo`: символы при вводе скрыты.

Сборка с тестами:

```powershell
.\mvnw.cmd clean verify
```

Ожидаемый результат: `BUILD SUCCESS`. На этапе общего каркаса выполняется семь тестов. `FoundationWebTests` проверяет доступ к страницам, JSON-ошибки, валидацию и CSRF без БД. `SapargoApplicationTests` загружает приложение и требует работающий PostgreSQL. Бизнес-сценарии проверяются по мере реализации соответствующих задач.

Запуск после успешной сборки:

```powershell
.\mvnw.cmd spring-boot:run
```

Ожидаемый результат: `Started SapargoApplication`. Приложение использует порт `8080`. Остановка: `Ctrl+C`.

Переменные `$env:...` действуют в текущем терминале. После его закрытия их нужно задать снова. Для запуска кнопкой IDEA используется отдельная конфигурация.

## Запуск из IntelliJ IDEA

1. Открыть `Run -> Edit Configurations`.
2. Выбрать конфигурацию `SapargoApplication`. Если её нет, создать конфигурацию типа `Application` с главным классом `kg.attractor.sapargo.SapargoApplication`, модулем приложения и JDK 17.
3. В поле `Environment variables` добавить `DB_URL`, `DB_USERNAME` и `DB_PASSWORD` со своими значениями из таблицы выше. При необходимости включить поле через `Modify options`.
4. Оставить `Store as project file` выключенным для конфигурации с локальным паролем.
5. Нажать `Apply -> OK` и запустить `SapargoApplication`.

Перед запуском из IDEA остановить экземпляр приложения в терминале, чтобы освободить порт `8080`.

## Карта

Карта, поиск адресов и маршруты работают через бесплатные сервисы OpenStreetMap (Leaflet, Nominatim, OSRM). Ключи и аккаунты не нужны. Перед первым запуском положить Leaflet 1.9.4 в `src/main/resources/static/vendor/leaflet/` по инструкции в [docs/maps.md](docs/maps.md#3-настройка). Необязательные переменные: `MAP_NOMINATIM_URL`, `MAP_OSRM_URL`, `MAP_USER_AGENT`. Проверка: http://localhost:8080/map-demo.html.

## Авторизация на текущем этапе

Начальная страница доступна по `http://localhost:8080/` без входа. Это заглушка до реализации ленты в #6.

- `GET /api/csrf` выдаёт токен для изменяющих запросов.
- Запрос защищённого API без входа возвращает JSON с кодом 401.
- Изменяющий запрос без действительного CSRF-токена возвращает JSON с кодом 403.
- `POST /api/auth/login` принимает поля формы `email` и `password`; вход и выход используют сессию.

До реализации #8 Spring Security создаёт временного пользователя `user` и выводит его пароль в строке `Using generated security password`. Это пароль приложения, отдельный от PostgreSQL. Пользователей из БД и регистрации пока нет; страницу входа добавляет #6. Подробности запросов описаны в `docs/api.md`.

## Git и обновление документации

Основная ветка: `main`.

В репозитории хранятся исходники, `pom.xml`, `.mvn`, `mvnw`, `mvnw.cmd`, `.gitattributes`, `.gitignore`, общая конфигурация и README.

Локальные настройки IDE, результаты сборки, логи и файлы с локальными паролями исключаются через `.gitignore`.

README обновляется при изменении стека, параметров подключения, способа запуска и согласованных командных правил. Требования к фронтенду, авторизации и данным первого прототипа описаны в `docs/prototype.md`; порядок совместной работы - в `docs/team-workflow.md`.

### Работа с ветками

Новые ветки создаются от актуальной `main`. Формат: `<type>/<issue-number>-<short-description>`. Название пишется по-английски, строчными буквами; слова разделяются дефисами.

| Тип | Назначение | Пример |
| --- | --- | --- |
| `feature` | Новая функциональность | `feature/8-auth` |
| `bugfix` | Исправление ошибки | `bugfix/8-login-error` |
| `refactor` | Переработка кода без изменения поведения | `refactor/10-trip-service` |
| `test` | Добавление или изменение тестов | `test/12-passenger-requests` |
| `docs` | Документация | `docs/12-api` |
| `chore` | Общая настройка проекта | `chore/12-foundation` |
| `hotfix` | Срочное исправление работающего сервиса | `hotfix/8-login-error` |

1. Исполнитель работает в своей ветке и отправляет её на GitHub через `git push`.
2. Для передачи результата создаёт Pull Request в `main`: указывает номер задачи, выполненную часть и результаты проверки.
3. Альмухамед проверяет выполнение требований, Ян - техническую часть. Работу Альмухамеда проверяет Ян.
4. Слияние Pull Request в `main` выполняет только Ян. Самостоятельно сливать изменения и отправлять коммиты прямо в `main` не нужно.
5. После слияния участники включают необходимые обновления из `main` в свои рабочие ветки.

Большую задачу можно передавать проверяемыми частями через несколько Pull Request. Например, каркас из #12 передаётся отдельно от пассажирских заявок. Для нового этапа после слияния создаётся новая ветка от обновлённой `main`.

В описании Pull Request указывать `Задача: #12` с нужным номером. Не использовать `Closes`, `Fixes`, `Resolves` и автоматическую связь для закрытия Issue: задача закрывается проверяющим отдельно, после приёмки всех критериев и записи фактического времени.
