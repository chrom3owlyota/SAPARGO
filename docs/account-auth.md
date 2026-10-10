# Account / Authentication API

Все POST/PATCH-запросы требуют CSRF. Сначала GET `/api/csrf`, затем отправить полученный `X-CSRF-TOKEN`.

## Регистрация клиента

POST `/api/auth/register`

```json
{
  "name": "Клиент",
  "email": "client@example.com",
  "password": "example123",
  "passwordConfirmation": "example123",
  "language": "ru",
  "phone": null,
  "vehicle": null
}
```

Успех: `201 AccountResponse`. Сессия авторизована сразу.

## Регистрация водителя

POST `/api/auth/register`

```json
{
  "name": "Водитель",
  "email": "driver@example.com",
  "password": "example123",
  "passwordConfirmation": "example123",
  "language": "ky",
  "phone": "+996700123456",
  "vehicle": {
    "type": "PORTER",
    "brand": "Hyundai",
    "model": "Porter",
    "licensePlate": "01KG123ABC",
    "color": "White",
    "passengerCapacity": 1,
    "loadCapacityKg": 1000,
    "bodyType": "CLOSED"
  }
}
```

Создаются один аккаунт и один автомобиль в одной транзакции. Роли: `CLIENT`, `DRIVER`.

## Вход

POST `/api/auth/login`, `application/x-www-form-urlencoded`:

```text
email=client@example.com&password=example123
```

Успех: `204`.

## Текущий аккаунт

GET `/api/account`

## Выход

POST `/api/auth/logout`

## Телефон

PATCH `/api/account/phone`

```json
{"phone":"+996700123456"}
```

## Язык

PATCH `/api/account/language`

```json
{"language":"ky"}
```

## Добавление автомобиля существующему клиенту

POST `/api/account/vehicle`

```json
{
  "type": "CAR",
  "brand": "Toyota",
  "model": "Camry",
  "licensePlate": "01KG123ABC",
  "color": "Black",
  "passengerCapacity": 4,
  "loadCapacityKg": null,
  "bodyType": null
}
```

Телефон должен быть сохранён заранее. После успешного добавления пользователю добавляется роль `DRIVER`.

Повторное добавление автомобиля: `409 vehicle_already_exists`.

## Проверка регистрации и аккаунтов

Поле `language` при регистрации обязательно: допустимы `ru` и `ky`.

Проверки запускаются с работающей PostgreSQL и переменными подключения `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` в терминале:

```powershell
.\mvnw.cmd "-Dtest=AuthAccountIntegrationTest" test
```

Набор проверяет обязательность языка, регистрацию клиента и водителя, откат неуспешной регистрации, повторный email, вход и выход, сохранение телефона, языка и автомобиля, обновление роли в сессии и изоляцию двух авторизованных аккаунтов. Запросы проходят через контроллеры и фильтры безопасности с CSRF-токенами.

Тесты создают аккаунты с уникальными адресами `auth-test-...@example.com` и после каждого сценария удаляют созданные ими записи. Успешный результат: `Tests run: 6, Failures: 0, Errors: 0` и `BUILD SUCCESS`.
