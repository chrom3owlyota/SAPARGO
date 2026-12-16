# SaparGO

SaparGO - сервис для поездок и перевозок по Кыргызстану. Здесь можно найти попутку в другой город, передать посылку или найти машину для перевозки груза. Водители публикуют свои поездки и находят пассажиров и заказы, а пассажирам и отправителям не нужно искать объявления по чатам и соцсетям.

## Для кого

Пассажир ищет поездку по маршруту и дате и отправляет водителю заявку на место. Если подходящей поездки нет, он может сам опубликовать заявку, и водители откликнутся на неё.

Отправитель может передать посылку с водителем, который едет в нужный город, или разместить заявку на перевозку груза, например при переезде.

Водитель публикует поездки и свободный транспорт, берёт попутные посылки и грузы, откликается на заявки и предлагает свою цену.

## Возможности

- поиск и публикация поездок, посылок и грузоперевозок
- заявки, предложения цены и выбор исполнителя
- маршрут на карте
- чат, уведомления и избранное
- профили и отзывы
- баланс водителя и продвижение объявлений
- интерфейс на кыргызском, русском и английском

## Технологии

- сервер: Java 17, Spring Boot, PostgreSQL, миграции Liquibase
- фронт: React, TypeScript, Vite, React Router, TanStack Query
- карта: Leaflet и OpenStreetMap, поиск мест через Photon и Nominatim, маршруты через OSRM
- выкладка: GitHub Actions, Docker, Nginx

## Как выглядит

Демо: [95.85.47.136](https://95.85.47.136/)

<img src="docs/images/home.jpg" alt="Главная" width="620"> <img src="docs/images/trip-mobile.jpg" alt="Поездка на телефоне" width="200">

## Запуск

Нужны Git и Docker:

```powershell
git clone https://github.com/chrom3owlyota/SAPARGO.git SAPARGO
docker compose -f SAPARGO/compose.yaml up -d --build
```

Сайт откроется на [localhost:18080](http://localhost:18080/). Демо-учётки `driver1@demo.test`, `driver2@demo.test`, `client1@demo.test`, `client2@demo.test`, пароль `qwer`.

Запуск без Docker, тесты, письма и первый администратор - в [docs/local-run.md](docs/local-run.md).

## Документация

- [Заказы и правила перевозок](docs/orders.md)
- [Аккаунт и вход](docs/accounts.md)
- [Поиск и карта](docs/search-and-maps.md)
- [Уведомления и чат](docs/notifications.md)
- [Баланс, комиссия и продвижение](docs/balance-and-promotion.md)
- [Админка](docs/admin.md)
- [API и Swagger](docs/api.md)
- [Структура проекта](docs/structure.md) и [база данных](docs/database.md)
- [Локальный запуск](docs/local-run.md)
- [Сборка и выкладка](docs/deploy.md)
- [Как мы работаем](docs/team-workflow.md)
- [Материалы для QA](qa/README.md)
- [Задачи](https://github.com/chrom3owlyota/SAPARGO/issues)
