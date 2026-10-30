# Регистрация и аккаунт

Адреса запросов и ограничения полей находятся в [API](api.md#5-операции-аккаунта). Все запросы фронта проходят через `frontend/src/api.ts`: он передаёт cookie сессии и CSRF-токен для изменяющих операций.

## Регистрация

`POST /api/auth/register` принимает JSON. Пример регистрации водителя:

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

Для клиента передать `vehicle: null`; телефон можно добавить перед первой публикацией или заявкой. Язык обязателен: `ru` или `ky`. Бэк создаёт аккаунт и автомобиль в одной транзакции, возвращает `201 AccountResponse` и открывает сессию.

## Вход и редактирование

Вход: `POST /api/auth/login`, формат `application/x-www-form-urlencoded`, поля `email` и `password`. Успешный ответ: `204`. Выход: `POST /api/auth/logout`.

`GET /api/account` возвращает текущий аккаунт. Имя, телефон и язык меняются через `PATCH /api/account/name`, `/phone` и `/language`.

Клиент с телефоном добавляет автомобиль через `POST /api/account/vehicle` и получает роль водителя. Повторное добавление возвращает `409 vehicle_already_exists`. Изменение существующего автомобиля: `PUT /api/account/vehicle`; ограничения описаны в [разделе профиля](api.md#12-профиль-публичный-профиль-и-мои).

После входа, регистрации или выхода перед следующим изменением нужен новый CSRF-токен. API-клиент сбрасывает старый токен автоматически. Пароли и хеши в ответах не возвращаются.
