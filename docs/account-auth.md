# Регистрация и аккаунт

Полный список операций, ограничения полей и ответы находятся в [API](api.md#5-операции-аккаунта).

Перед POST/PATCH получить `GET /api/csrf` и передать `token` в заголовке с именем `headerName`. Авторизация использует сессию браузера; после входа, регистрации и выхода нужно получить новый CSRF-токен.

## Регистрация водителя

`POST /api/auth/register`, JSON:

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
    "color": "Белый",
    "passengerCapacity": 1,
    "loadCapacityKg": "1000.000",
    "bodyType": "CLOSED"
  }
}
```

Создаются аккаунт и автомобиль; ответ — `201 AccountResponse`, пользователь сразу входит в систему. Для регистрации клиента передать `vehicle: null`; телефон можно добавить перед первым действием. Поле `language` обязательно: `ru` или `ky`.

## Вход и данные аккаунта

Вход: `POST /api/auth/login` с формой `application/x-www-form-urlencoded`, поля `email` и `password`; успешный ответ — 204. Текущий аккаунт возвращает `GET /api/account`.

Телефон и язык изменяются через `PATCH /api/account/phone` и `PATCH /api/account/language`. Клиент с телефоном может добавить автомобиль через `POST /api/account/vehicle`; после этого получает роль водителя. Повторное добавление автомобиля возвращает `409 vehicle_already_exists`.

## Проверка

С параметрами тестовой PostgreSQL из [README](../README.md#сборка-и-тесты), в корне проекта:

```powershell
.\mvnw.cmd "-Dtest=AuthAccountIntegrationTest" test
```
