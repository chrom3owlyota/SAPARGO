# API

Полное описание всех запросов, полей и ответов - в Swagger, он поднимается вместе с приложением:

- локально: http://localhost:8080/swagger-ui.html (через Docker - порт 18080);
- на сервере: https://95.85.47.136/swagger-ui.html;
- схема OpenAPI: `/v3/api-docs`.

В Swagger можно сразу выполнять запросы: войди через `POST /api/auth/login` (Try it out, email и пароль, Execute), дальше сессия и CSRF подставляются сами. Запросы выполняются по-настоящему и меняют данные в той базе, к которой подключено приложение.

Ниже только общие правила, которые в Swagger не видно.

## Общие правила

- Все адреса начинаются с `/api`. Тела в JSON, кроме входа (обычная форма) и загрузки файлов (`multipart/form-data`).
- Авторизация через сессию (cookie `JSESSIONID`), JWT нет. Сессии хранятся в базе, поэтому переживают перезапуск и выкладку.
- Перед любым POST, PUT, PATCH или DELETE нужен CSRF: `GET /api/csrf` возвращает `headerName` и `token`, токен передаётся в этом заголовке. После входа, регистрации и выхода токен надо взять заново. `frontend/src/api.ts` делает это сам.
- Кто автор, водитель или владелец, сервер берёт из сессии. ID текущего пользователя в запросах не передаём.
- Страницы: `?page=0&size=20`, ответ `items`, `page`, `size`, `totalElements`. Размер страницы обычно до 50.
- Деньги приходят строкой с двумя знаками (`"700.00"`), валюта сом. Вес - строкой в кг.
- Время в ISO 8601 с `+06:00`. Фильтр `date=2026-12-16` означает сутки по Бишкеку.
- Языки: `ru`, `ky`, `en`. Кыргызский - именно `ky`.
- У публикаций и заявок кроме UUID есть публичный номер `publicId` (`SGO...`), его показываем людям. В адресах API всегда UUID.

## Ошибки

| Код | Когда |
| --- | --- |
| 400 `validation_failed` | Неверные данные. В `fieldErrors` по каждому полю код ошибки |
| 401 | Нет входа |
| 403 | Нет прав или нет CSRF (`csrf_invalid`) |
| 404 `not_found` | Записи нет, или она чужая и приватная |
| 409 | Действие не подходит под текущее состояние, например `phone_required`, `vehicle_required`, `no_seats`, `driver_balance_negative` |
| 429 | Слишком часто, например письма восстановления пароля или поиск по карте |

Код ошибки стабильный, текст для пользователя фронт берёт из переводов по этому коду.

## Группы запросов

| Что | Адреса |
| --- | --- |
| Аккаунт и вход | `/api/auth/*`, `/api/account/*`, `/api/csrf`, `/api/phone-countries`, `/api/license-plates/rules` |
| Поездки и места | `/api/trips`, `/api/passenger-requests`, `/api/parcel-requests` |
| Заявки с предложениями | `/api/ride-requests`, `/api/ride-offers`, `/api/parcel-orders`, `/api/parcel-offers`, `/api/cargo-requests`, `/api/animal-requests`, `/api/cargo-offers` |
| Свободный транспорт | `/api/free-transports`, `/api/free-transport-requests` |
| Мои заказы и история | `/api/my/*`, `/api/orders/{type}/{id}/history` |
| Чат | `/api/chats` |
| Уведомления | `/api/notifications` |
| Отзывы, избранное, жалобы, фото | `/api/.../review`, `/api/favorites`, `/api/complaints`, `/api/photos` |
| Карта | `/api/maps/places`, `/api/maps/route` |
| Баланс водителя | `/api/balance` |
| Справочники | `/api/catalog`, `/api/directions/popular` |
| Админка | `/api/admin/**`, только роль ADMIN |

Бизнес-правила по заказам описаны в [orders.md](orders.md), по аккаунту - в [accounts.md](accounts.md).
