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

Файлы находятся в `src/main/resources/static` и открываются через приложение.

| Файлы | Назначение |
| --- | --- |
| `index.html`, `js/feed.js` | Лента, поиск и раздел «Мои» |
| `auth.html`, `js/auth.js` | Вход, регистрация и добавление автомобиля |
| `create.html`, `js/publication-form.js` | Создание поездки или грузовой заявки |
| `details.html`, `js/publication-details.js` | Публикация, заявки и решения участников |
| `profile.html`, `css/profile.css`, `js/profile.js` | Личный профиль: имя, телефон, автомобиль |
| `user.html`, `js/user-profile.js` | Публичный профиль пользователя |
| `js/vehicle-form.js` | Общая форма автомобиля для регистрации и профиля |
| `js/api.js`, `js/services.js` | Запросы к серверу и CSRF |
| `js/layout.js`, `js/ui.js` | Общие элементы, форматирование и ошибки |
| `js/place-input.js`, `js/map.js` | Выбор адресов и отображение маршрута |
| `js/i18n.js`, `i18n/ru.json`, `i18n/kg.json` | Языки интерфейса; код кыргызского в API — `ky` |
| `css/` | Общие стили и стили страниц |
| `vendor/` | UIkit, Leaflet и шрифт Onest |

Рабочие страницы используют серверные данные. `map-demo.html` служит отдельной страницей проверки карты.

## Тесты

Java-тесты находятся в `src/test/java`, браузерные — в `e2e/`. Запуск описан в [README](../README.md#сборка-и-тесты) и [инструкции Playwright](browser-tests.md).
