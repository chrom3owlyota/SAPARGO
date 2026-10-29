# Структура проекта

Корневой Java-пакет — `kg.attractor.sapargo`.

## Сервер

| Каталог | Назначение |
| --- | --- |
| `controller` | HTTP-запросы, проверка входных DTO и ответы |
| `service`, `service/impl` | Правила перевозок, транзакции и операции с данными |
| `repository` | Запросы к PostgreSQL через Spring Data JPA |
| `models`, `models/enums`, `models/converters` | Сущности, статусы и преобразование языка |
| `dto` | Поля запросов и ответов |
| `config`, `security` | Сессионная авторизация, CSRF и права доступа |
| `exception` | Общий формат ошибок |

Настройки находятся в `src/main/resources/application.yaml`, миграции — в `src/main/resources/db/changelog/`. Контроллеры возвращают DTO; правила API описаны в [api.md](api.md).

## Интерфейс

Исходники находятся в `frontend/src`. Vite создаёт `frontend/dist`, Maven кладёт его в `static` внутри JAR. Docker собирает фронт и сервер, а затем запускает только Java.

| Каталог или файл | Назначение |
| --- | --- |
| `App.tsx` | Маршруты, проверка сессии и переходы |
| `pages` | Главная, поиск, публикации, профиль и остальные страницы |
| `components` | Поля, карта, фотографии, отзывы и общие элементы |
| `publications` | Формы и действия пассажирских, грузовых и посылочных сценариев |
| `free-transport` | Объявления свободного транспорта и запросы |
| `orders` | Заявки, предложения и история |
| `api.ts` | HTTP-запросы, CSRF и ошибки API |
| `session.tsx` | Аккаунт и режим клиента или водителя |
| `useDraft.ts` | Черновики форм в текущей вкладке |
| `i18n.tsx`, `i18n` | Переводы RU/KY; код кыргызского в API: `ky` |
| `layout.tsx`, `styles`, `assets` | Мобильный и настольный режимы, стили, изображения и шрифты |

Прямые ссылки вида `profile.html` и `details.html?type=…&id=…` сохранены. `frontend/scripts/html-aliases.mjs` создаёт для них точки входа в React при сборке.

Подготовленные разделы без API описаны в [frontend-connections.md](frontend-connections.md).

## Проверки и запуск

- `src/test/java`: Java, API и PostgreSQL.
- `frontend/tests`: интерфейс с подготовленными ответами API.
- `frontend/live-tests`: сценарии с настоящим Spring и тестовой БД.
- `.github/scripts/check-demo-startup.py`: демонстрационные данные, четыре входа и сохранение изменений после перезапуска.
- `.github/workflows/react-verification.yml`: общий прогон для PR в `main` и изменений в `main`.

Команды запуска находятся в [README](../README.md), браузерные проверки в [browser-tests.md](browser-tests.md).
