# SaparGO

Транспортный маркетплейс для Кыргызстана: пассажирские поездки, посылки и грузовые перевозки. Интерфейс на русском и кыргызском языках.

## Требования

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
