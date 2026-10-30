# Структура проекта

## Бэк

Java-код находится в `src/main/java/kg/attractor/sapargo`.

| Каталог | Назначение |
| --- | --- |
| `controller` | HTTP-запросы, входные DTO и ответы |
| `service`, `service/impl` | Правила перевозок, транзакции и операции с данными |
| `repository` | Запросы к PostgreSQL через Spring Data JPA |
| `models`, `models/enums`, `models/converters` | Сущности, статусы и преобразование языка |
| `dto` | Поля запросов и ответов |
| `config`, `security` | Настройки, сессионная авторизация, CSRF и права доступа |
| `exception` | Общий формат ошибок |

Настройки приложения находятся в `src/main/resources/application.yaml`, миграции в `src/main/resources/db/changelog`. Контроллеры возвращают DTO; их поля описаны в [api.md](api.md).

## Фронт

Исходники находятся в `frontend/src`. Vite создаёт `frontend/dist`, Maven включает его в `static` внутри JAR. Docker собирает фронт и бэк, затем запускает Java-приложение.

| Каталог или файл | Назначение |
| --- | --- |
| `App.tsx` | Маршруты, проверка сессии и переходы |
| `pages` | Страницы приложения |
| `components` | Поля, карта, фотографии, отзывы и общие элементы |
| `publications` | Формы и действия для поездок, пассажирских заявок, грузов и посылок |
| `free-transport` | Объявления свободного транспорта и запросы |
| `orders` | Заказы, предложения и история |
| `api.ts` | HTTP-запросы, CSRF и ошибки API |
| `session.tsx` | Аккаунт и режим клиента или водителя |
| `useDraft.ts` | Черновики форм в текущей вкладке |
| `i18n.tsx`, `i18n` | Переводы RU/KY; код кыргызского в API: `ky` |
| `layout.tsx`, `styles`, `assets` | Адаптация экрана, стили, изображения и шрифты |

Ссылки вида `profile.html` и `details.html?type=...&id=...` открывают React. Файл `frontend/scripts/html-aliases.mjs` создаёт эти точки входа при сборке.

## Остальные каталоги

- `deploy`: настройки Nginx на серваке и скрипт их применения. Обычный запуск бэка из IDEA их не использует.
- `docs`: инструкции и описание приложения.
- `src/test/java`: проверки Java-кода, API и работы с PostgreSQL.
- `frontend/tests`: проверки интерфейса с подготовленными ответами API.
- `frontend/live-tests`: сценарии с запущенным бэком и тестовой БД.

Запуск описан в [README](../README.md), проверки интерфейса в [browser-tests.md](browser-tests.md), незавершённые подключения в [frontend-connections.md](frontend-connections.md).
