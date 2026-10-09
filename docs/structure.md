gi# Структура первого прототипа

[Функции](prototype.md) · [Порядок работы](team-workflow.md) · [Контракт API](api.md)

## Что уже добавляет общий каркас

- `SecurityConfig`: доступ к статике и публичному чтению, сессия, обработчики входа/выхода, CSRF.
- `CsrfController` и `CsrfResponse`: получение токена для изменяющих запросов.
- `ApiErrorResponse`, `ApiException`, `ApiExceptionHandler`, `SecurityErrorWriter`: единая структура ошибок MVC и Security.
- `static/js/api.js`: запросы, CSRF, вход/выход и ошибки; без автоматического повторения записывающих запросов.
- `static/index.html`, `static/css/common.css`: начальная страница и базовые стили; в #6 заменены страницами прототипа.
- `FoundationWebTests`: проверки доступа, CSRF и ошибок без PostgreSQL.

Регистрация, пользователи из БД, остальные HTML-страницы, сущности и прикладные операции ещё не реализованы. До #8 сохраняется временный пользователь Spring Security; наличие адреса в контракте не означает наличие готового контроллера.

## Java

Корневой пакет: `kg.attractor.sapargo`. Контроллер принимает DTO и вызывает сервис; сервис проверяет права и выполняет операцию; репозиторий работает с БД. JPA-сущности напрямую в JSON не возвращаются.

| Задача | Основные классы, создаваемые в ходе реализации |
| --- | --- |
| #7 | `models.User`, `Role`, `Vehicle`, `Trip`, `PassengerRequest`, `ParcelRequest`, `CargoRequest`, `CargoOffer`; встраиваемый `Location`; репозитории этих сущностей |
| #7 | `models.enums.RoleName`, `Language`, `VehicleType`, `BodyType`, `TripStatus`, `PassengerRequestStatus`, `ParcelRequestStatus`, `CargoRequestStatus`, `CargoOfferStatus` |
| #8 | `AuthController`, `AccountController`, `VehicleController`; `AuthService`/`AuthServiceImpl`, `AccountService`/`AccountServiceImpl`, `VehicleService`/`VehicleServiceImpl`; `UserDetailsServiceImpl` |
| #9 | `MapController`, `MapService`/`MapServiceImpl`, `static/js/map.js`; `docs/maps.md` |
| #10 | `TripController`, `TripService`/`TripServiceImpl`, `CargoRequestController`, `CargoRequestService`/`CargoRequestServiceImpl` |
| #11 | `ParcelRequestController`, `ParcelRequestService`/`ParcelRequestServiceImpl`, `CargoOfferController`, `CargoOfferService`/`CargoOfferServiceImpl` |
| #12 | `PassengerRequestController`, `PassengerRequestService`/`PassengerRequestServiceImpl`; операции мест, отмены и завершения в существующих Trip/CargoRequest сервисах и контроллерах |

Контроллеры — в `controller`, интерфейсы сервисов — в `service`, реализации — в `service.impl`, репозитории — в `repository`, DTO — в `dto`. Например, `Trip` — сущность, `TripCreateRequest` — входной DTO, `TripResponse` — ответ. Имена DTO перечислены в API. Пустые классы для будущих функций заранее не создаются.

Сначала #7 передаёт аккаунт, роли, автомобиль и их репозитории для #8; остальные модели можно добавить следующим коммитом. Общие сущности и перечисления создаются только в #7. В другой задаче добавляются необходимые методы существующего репозитория, а не его копия.

За контроллеры Trip/CargoRequest вначале отвечает #10. Для #12 добавляются методы в эти же классы после получения актуальных изменений. Переименование общего поля или изменение JSON одновременно отражается в `api.md` и связанных формах.

## Фронтенд

Все файлы находятся в `src/main/resources/static`. Открывать страницы через `http://localhost:8080`, а не двойным кликом по HTML.

| Файлы | Назначение |
| --- | --- |
| `index.html`, `css/feed.css`, `js/feed.js` | Лента, поиск, вкладки «Мои» |
| `auth.html`, `css/auth.css`, `js/auth.js` | Вход, регистрация и форма автомобиля |
| `create.html`, `css/publication-form.css`, `js/publication-form.js` | Создание поездки или грузовой заявки |
| `details.html`, `css/publication-details.css`, `js/publication-details.js` | Подробности, заявки и решения сторон |
| `css/common.css` | Общие стили |
| `js/api.js` | Общие запросы к серверу |
| `js/services.js` | Все операции страниц с данными; переключатель демо-данных и сервера |
| `js/layout.js`, `js/ui.js` | Шапка, подвал, аккаунт; общие элементы, форматирование, ошибки полей и состояния |
| `js/place-input.js` | Временный выбор точки из подсказок `/api/maps/places` до подключения карты |
| `js/demo/demo-data.js`, `js/demo/demo-api.js` | Демонстрационные данные и их обработка по правилам `api.md` |
| `js/i18n.js`, `i18n/ru.json`, `i18n/kg.json` | Переключение языка и словари интерфейса |
| `js/map.js` | Поиск точек и отображение маршрута |
| `vendor/` | Локальные файлы выбранных библиотек: UIkit 3.25, шрифт Onest |

JS подключается как модуль: `<script type="module" src="/js/feed.js"></script>`. Внутри используется `import { apiRequest } from './api.js';`. Пароли и сессионные токены не сохраняются в localStorage. Язык гостя можно сохранить под ключом `sapargo.language` (`ru`/`ky`). После входа источником языка становится `/api/account`.

Страницы получают данные только через `services.js`. Пока `USE_DEMO_DATA = true`, используются демонстрационные данные: они хранятся в sessionStorage текущей вкладки, демо-аккаунты и пароль показаны на `auth.html`. Для проверки состояний к адресу страницы добавляется `?demo=error` (ошибка загрузки), `?demo=empty` (пустой поиск), `?demo=places-error` (ошибка поиска адресов) или `?demo=fail` (ошибка сервера при сохранении). Для подключения сервера в #12 достаточно поставить `USE_DEMO_DATA = false`: серверная часть `services.js` уже вызывает адреса из `api.md`.

Тексты интерфейса хранятся в `i18n/ru.json` и `i18n/kg.json` с одинаковыми ключами. Если ключа нет в `kg.json`, показывается русский текст. Код языка в API и в `sapargo.language` остаётся `ky`.

Для подробностей: `/details.html?type=trip&id=12` или `?type=cargo&id=15`. Для создания: `/create.html?type=trip` или `?type=cargo`. Для авторизации: `/auth.html?mode=login` или `?mode=register`; для добавления автомобиля — `?mode=vehicle`.

## Проверка общего каркаса

1. JDK 17; переменные подключения и PostgreSQL по README.
2. `./mvnw clean verify` (Windows: `.\mvnw.cmd clean verify`). Существующий `SapargoApplicationTests` требует БД. Новые `FoundationWebTests` используют только web-слой.
3. `./mvnw spring-boot:run`, затем открыть `/`: видна начальная страница.
4. `/api/csrf` возвращает JSON с токеном; `/api/account` без входа — JSON 401, без перенаправления.
5. Запрос регистрации без CSRF возвращает 403. Корректная регистрация пока не проверяется: её реализация относится к #8.

Liquibase, настройки БД и зависимости этим каркасом не меняются. Включение миграций выполняется в #7. После подключения бизнес-функций проверяются все три сценария из описания прототипа.

Техническая основа: [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html), [Spring Boot MVC tests](https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html).
