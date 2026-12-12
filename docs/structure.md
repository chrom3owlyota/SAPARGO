# Структура проекта

## Бэк

Код лежит в `src/main/java/kg/attractor/sapargo`.

| Папка | Что там |
| --- | --- |
| `controller` | REST-контроллеры |
| `service`, `service/impl` | Бизнес-логика и транзакции |
| `service/moderation` | Действия модерации по видам перевозок |
| `repository` | Запросы к PostgreSQL через JPA и JDBC |
| `models` | Сущности и enum-ы статусов |
| `dto` | Запросы и ответы API |
| `config`, `security` | Настройки, сессии, CSRF и права доступа |
| `exception` | Общий формат ошибок |

Настройки в `src/main/resources/application.yaml`, миграции Liquibase в `src/main/resources/db/changelog`. Демо-данные для сервера отдельно, в `src/main/resources/db/mentor`, они применяются только с профилем `demo`.

Тесты в `src/test/java`. Большая часть - интеграционные, на настоящей PostgreSQL, поэтому для них нужна отдельная тестовая база.

## Фронт

React и TypeScript в `frontend/src`. Vite собирает `frontend/dist`, а Maven кладёт его в JAR, так что фронт и бэк выкладываются одним файлом.

| Папка или файл | Что там |
| --- | --- |
| `App.tsx` | Маршруты и проверка сессии |
| `pages` | Страницы |
| `components` | Общие компоненты: поля, карта, фото, отзывы |
| `publications` | Формы и действия публикаций |
| `free-transport` | Свободный транспорт |
| `orders` | Списки заказов и история |
| `admin` | Админка |
| `api.ts` | Все запросы к API: сессия, CSRF, ошибки |
| `session.tsx` | Текущий аккаунт и режим клиента или водителя |
| `i18n` | Переводы на русский, кыргызский и английский |

Страницы вида `profile.html` и `details.html?type=...&id=...` открывают тот же React. Эти HTML-файлы создаёт `frontend/scripts/html-aliases.mjs` при сборке.

Для разработки фронта отдельно: запусти Spring на 8080, потом `npm run dev --prefix frontend`. Vite откроется на `http://127.0.0.1:5173` и будет проксировать `/api` в Spring.

Проверки интерфейса лежат в `frontend/scripts` и запускаются как `npm run test:<имя> --prefix frontend`. Они работают без браузера и без сервера, ответы API в них подставлены.

## Остальное

- `deploy` - скрипты выкладки и настройки Nginx на сервере, см. [deploy.md](deploy.md).
- `scripts` - `ci.sh` для CI и скрипты генерации демо-данных.
- `qa` - дамп демо-базы, схема БД и материалы для тестировщика.
