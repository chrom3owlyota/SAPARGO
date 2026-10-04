# SAPARGO

Проект транспортного маркетплейса для Кыргызстана.

## Документация прототипа

- [Функции, экраны и правила первого прототипа](docs/prototype.md)
- [Задачи, ответственные и порядок работы](docs/team-workflow.md)
- [GitHub Issues](https://github.com/chrom3owlyota/SAPARGO/issues) - постановки, ежедневные записи о работе и результаты проверки

## Стек

| Компонент | Версия или назначение |
|---|---|
| Java | 17 |
| Spring Boot | 4.1.1 |
| Maven | Через Maven Wrapper, текущая версия 3.9.16 |
| PostgreSQL | 18, запуск проверен на 18.6 |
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

- Подготовлена структура backend-приложения.
- Настроено подключение к PostgreSQL через переменные окружения.
- Проверены сборка, тест загрузки контекста и запуск приложения.
- Бизнес-логика, сущности и таблицы приложения пока не реализованы.
- Liquibase временно отключён: `spring.liquibase.enabled: false`.
- Hibernate не создаёт и не изменяет таблицы: `spring.jpa.hibernate.ddl-auto: none`.
- Схема БД будет добавлена через Liquibase после согласования.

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
$env:DB_PASSWORD = Read-Host "Пароль пользователя sapargo"
```

Текст в кавычках у `Read-Host` - подпись запроса. Сам пароль вводится после запуска этой команды. В Windows PowerShell такой ввод виден в терминале: перед отправкой логов убрать строку с введённым паролем.

Сборка с тестами:

```powershell
.\mvnw.cmd clean verify
```

Ожидаемый результат: `BUILD SUCCESS`. Текущий тест загружает контекст приложения, поэтому ему тоже нужны PostgreSQL и настройки подключения. Он проверяет запуск каркаса, а не все будущие сценарии проекта.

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

## Авторизация на текущем этапе

Пока работает стандартная конфигурация Spring Security. При запуске в логах появляется `Using generated security password`. Это временный пароль входа в приложение, отдельный от пароля PostgreSQL. Пользователь для стандартной формы входа: `user`.

Собственных страниц и контроллеров пока нет. После входа запрос к `/` может вернуть 404. Собственная авторизация будет добавлена отдельной задачей.

## Git и обновление документации

Основная ветка: `main`.

В репозитории хранятся исходники, `pom.xml`, `.mvn`, `mvnw`, `mvnw.cmd`, `.gitattributes`, `.gitignore`, общая конфигурация и README.

Локальные настройки IDE, результаты сборки, логи и файлы с локальными паролями исключаются через `.gitignore`.

README обновляется при изменении стека, параметров подключения, способа запуска и согласованных командных правил. Требования к фронтенду, авторизации и данным первого прототипа описаны в `docs/prototype.md`; порядок совместной работы - в `docs/team-workflow.md`.

Оформление веток в GitHub

<type>/<short-description>

Например:

feature/create-trip
feature/trip-search
feature/parcel-request
feature/transport-order
bugfix/login-error
bugfix/incorrect-trip-status
refactor/trip-service
docs/api-documentation

Основные типы
Тип	Когда использовать	Пример
feature/	Новая функциональность	feature/create-trip
bugfix/	Исправление бага	bugfix/trip-search-error
hotfix/	Срочное исправление production	hotfix/payment-error
refactor/	Изменение кода без изменения поведения	refactor/trip-service
test/	Добавление/изменение тестов	test/trip-service
docs/	Документация	docs/api-description
chore/	Технические изменения	chore/update-dependencies

