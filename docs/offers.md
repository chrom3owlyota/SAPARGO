# Посылки и предложения по грузовым заявкам (#11)

[Контракт API](api.md) · [Функции прототипа](prototype.md) · [Модель БД](database-model.md)

Что сделано: отправитель согласует с водителем цену перевозки посылки, а автор грузовой заявки выбирает одного исполнителя из предложений водителей. Всё решается на сервере, обе стороны видят одинаковый результат.

## 1. Классы

| Слой | Посылки | Предложения по грузу |
| --- | --- | --- |
| Контроллер | `ParcelRequestController` | `CargoOfferController` |
| Сервис | `ParcelRequestService` / `ParcelRequestServiceImpl` | `CargoOfferService` / `CargoOfferServiceImpl` |
| Входные DTO | `ParcelCreateRequest`, `PriceRequest` | `CargoOfferCreateRequest` |
| Ответы | `ParcelRequestResponse`, `TransportContactsResponse`, `PageResponse` | `CargoOfferResponse`, `TransportContactsResponse`, `PageResponse` |

Общие ответы `UserSummaryResponse`, `PublicVehicleResponse` и `PageResponse` добавлены здесь. Если #10 тоже их добавит, нужно оставить одну копию. Методы с блокировкой добавлены в существующие `TripRepository` и `CargoRequestRepository`, запросы для списков — в `ParcelRequestRepository` и `CargoOfferRepository`.

Текущий пользователь берётся из сессии через `UserService.getCurrentUser()` из #8. ID пользователя в запросах не передаётся.

## 2. Посылка: кто и что может

| Действие | Кто | Из статуса | В статус |
| --- | --- | --- | --- |
| Создать запрос | Отправитель с телефоном, не водитель этой поездки; поездка `PUBLISHED`, до отправления, `allowsParcels=true` | — | `WAITING_PRICE` |
| Предложить цену (`quote`) | Водитель поездки, один раз | `WAITING_PRICE` | `PRICE_OFFERED` |
| Принять цену (`accept`) | Только отправитель | `PRICE_OFFERED` | `CONFIRMED` |
| Отклонить (`reject`) | Водитель до цены или отправитель после цены | `WAITING_PRICE` / `PRICE_OFFERED` | `REJECTED` |
| Отменить (`cancel`) | Отправитель — свой запрос; водитель — только подтверждённую перевозку | `WAITING_PRICE`, `PRICE_OFFERED`, `CONFIRMED` | `CANCELLED` |
| Контакты | Обе стороны | `CONFIRMED`, `COMPLETED` | — |

- Посылка **не меняет** пассажирские места поездки.
- Цена после принятия не меняется: повторный `quote` возвращает `409 invalid_state`.
- Повторный `accept` подтверждённой посылки, повторный `reject` отклонённой и повторный `cancel` отменённой возвращают 200 без изменений.
- После времени отправления ожидающие запросы (`WAITING_PRICE`, `PRICE_OFFERED`) получают `CLOSED` при ближайшем чтении. Новые запросы, цена и принятие по закрытой или просроченной поездке возвращают `409 publication_closed`.
- Завершение и отмена всей поездки со связанными посылками — в #12.

## 3. Предложение по грузу: кто и что может

| Действие | Кто | Из статуса | Результат |
| --- | --- | --- | --- |
| Предложить цену | Водитель с телефоном и автомобилем нужного типа, не автор заявки; заявка `OPEN`, до отправления; не больше одного `PENDING`/`ACCEPTED` предложения от водителя | — | Предложение `PENDING` |
| Выбрать (`accept`) | Только автор заявки | `PENDING` | Предложение `ACCEPTED`, заявка `DRIVER_SELECTED`, остальные `PENDING` → `NOT_SELECTED` |
| Отозвать (`withdraw`) | Только водитель предложения | `PENDING` | `WITHDRAWN` |
| Контакты | Автор и выбранный водитель | Предложение `ACCEPTED`, заявка `DRIVER_SELECTED` или `COMPLETED` | — |

- Согласованная цена — это `price` принятого предложения. Она сохраняется, даже если больше бюджета клиента. Бюджет заявки не меняется.
- Отозванное, невыбранное и просроченное предложение выбрать нельзя: `409 invalid_state` или `409 publication_closed`.
- Повторный выбор уже принятого предложения — 200 без изменений. Повторный отзыв — тоже 200.
- После времени отправления ожидающие предложения получают `NOT_SELECTED` при ближайшем чтении.
- Отмена выбранного исполнителя выполняется через отмену грузовой заявки (#12).

## 4. Одновременные действия

Решения, которые меняют исполнителя или статус, блокируют родительскую запись в одной транзакции (`SELECT ... FOR UPDATE`): сначала поездку или грузовую заявку, затем саму посылку или предложение. Порядок блокировок всегда одинаковый.

Если клиент одновременно выбирает двух водителей, второй запрос ждёт, пока завершится первый, затем видит `DRIVER_SELECTED` и получает `409 driver_already_selected`. Создание предложения блокирует заявку так же, поэтому два одинаковых предложения от одного водителя не проходят даже при двойном нажатии. Это проверяет `OfferFlowIntegrationTest.offer4OnlyOneOfTwoSimultaneousSelectionsWins` двумя потоками на настоящей PostgreSQL.

Для дополнительной защиты на уровне БД #7 может добавить частичный уникальный индекс `cargo_offers (cargo_request_id, vehicle_id) WHERE status IN ('PENDING','ACCEPTED')`, как уже сделано для пассажирских заявок. Для правильной работы он не обязателен.

## 5. Примеры запросов и ответов

Все изменяющие запросы требуют входа и CSRF-заголовка, их делает `api.js`. Деньги в ответах — строки с двумя знаками; в запросе можно передать строку (`"300"`) или число. Время — `Asia/Bishkek`.

**Создать запрос на посылку**

```
POST /api/trips/{tripId}/parcel-requests
{"description":"Коробка с одеждой, 3 кг, 40 × 30 × 20 см"}
```

`201`:

```json
{"id":"8c4f2a71-5d93-4b60-a1e7-9c3e5b2d8046","tripId":"7b7f3d4a-7b0e-4c2a-9f5d-1e8a6b3c4d21","sender":{"id":"4e7a2c91-6b53-4d80-a1f9-3c5e7b2d9046","name":"Клиент"},"description":"Коробка с одеждой, 3 кг, 40 × 30 × 20 см","price":null,"status":"WAITING_PRICE","createdAt":"2026-10-08T12:10:00+06:00","updatedAt":"2026-10-08T12:10:00+06:00"}
```

**Водитель предлагает цену** → `POST /api/parcel-requests/{id}/quote` с телом `{"price":"300"}` → `200`, `"price":"300.00","status":"PRICE_OFFERED"`.

**Отправитель принимает** → `POST /api/parcel-requests/{id}/accept` без тела → `200`, `"status":"CONFIRMED"`.

**Контакты** → `GET /api/parcel-requests/{id}/contacts` → `200`:

```json
{"client":{"id":"4e7a2c91-6b53-4d80-a1f9-3c5e7b2d9046","name":"Клиент","phone":"+996700123456"},"driver":{"id":"2c4e8a91-5b6d-4f20-a7c3-91d2e5f6a8b4","name":"Водитель","phone":"+996555123456"},"licensePlate":"01KG123ABC"}
```

**Предложение по грузовой заявке**

```
POST /api/cargo-requests/{cargoRequestId}/offers
{"price":"2300","comment":"Могу завтра в 9:00"}
```

`201`:

```json
{"id":"3d7e1b52-9a64-4c80-b2f1-6e8a4c3d2b19","cargoRequestId":"5f2a8c13-4e97-4b61-a3d0-7c9e1b5f2a48","driver":{"id":"2c4e8a91-5b6d-4f20-a7c3-91d2e5f6a8b4","name":"Водитель"},"vehicle":{"id":"9a1c5e72-3d84-4b6f-8e20-c7a9d1f4b563","type":"PORTER","brand":"Hyundai","model":"Porter","color":"Белый","passengerCapacity":2,"loadCapacityKg":"1000.000","bodyType":"OPEN"},"price":"2300.00","comment":"Могу завтра в 9:00","status":"PENDING","createdAt":"2026-10-08T12:20:00+06:00","updatedAt":"2026-10-08T12:20:00+06:00"}
```

**Клиент выбирает водителя** → `POST /api/cargo-offers/{id}/accept` → `200`, `"status":"ACCEPTED"`. Грузовая заявка после этого возвращается со статусом `DRIVER_SELECTED`.

**Списки** — `GET /api/trips/{tripId}/parcel-requests`, `/api/my/parcel-requests`, `/api/cargo-requests/{id}/offers`, `/api/my/cargo-offers` с `page` (от 0) и `size` (1–50, по умолчанию 20). Ответ:

```json
{"items":[],"page":0,"size":20,"totalElements":0}
```

Сортировка: новые сверху (`createdAt DESC, id DESC`).

## 6. Ошибки

Форма ошибки общая: `{"status":409,"code":"driver_already_selected","fieldErrors":{}}`. Тексты на русском и кыргызском уже есть в словарях #6 (`i18n/ru.json`, `i18n/kg.json`, раздел `errors`); коды ниже совпадают с ними.

| HTTP | Код | Когда |
| --- | --- | --- |
| 400 | `validation_failed` | Пустое описание; цена отрицательная или больше двух знаков после точки (`fieldErrors.price`: `invalid_precision`, `out_of_range`, `required`) |
| 400 | `invalid_request` | Неправильный ID, `page < 0`, `size` вне 1–50 |
| 401 | `authentication_required` | Нет входа |
| 403 | `self_request` | Запрос на свою поездку или предложение на свою заявку |
| 403 | `forbidden` | Участник делает чужое действие: отправитель предлагает цену, водитель выбирает себя, посторонний смотрит список заявок поездки |
| 404 | `not_found` | Записи нет, или пользователь не участник (личные данные не раскрываются) |
| 409 | `phone_required` | У пользователя нет телефона |
| 409 | `vehicle_required` | У водителя нет автомобиля |
| 409 | `vehicle_type_mismatch` | Тип автомобиля не совпадает с требуемым в заявке |
| 409 | `parcels_not_allowed` | Водитель не принимает посылки в этой поездке |
| 409 | `publication_closed` | Поездка или заявка закрыта, отменена или время отправления прошло |
| 409 | `duplicate_offer` | У водителя уже есть ожидающее или принятое предложение по этой заявке |
| 409 | `driver_already_selected` | Исполнитель уже выбран |
| 409 | `invalid_state` | Действие недопустимо в текущем статусе (повторная цена, выбор отозванного предложения и т.п.) |
| 409 | `contacts_unavailable` | Перевозка ещё не подтверждена |

## 7. Как проверить

Автотесты (нужна локальная PostgreSQL из README):

```powershell
.\mvnw.cmd clean verify
```

Только эта задача:

```powershell
.\mvnw.cmd "-Dtest=OfferFlowIntegrationTest,OfferControllerTests" test
```

| Сценарий | Тест |
| --- | --- |
| OFFER-1: цена 300, отправитель принимает, места не меняются | `offer1SenderAcceptsDriverPriceAndSeatsStayTheSame` |
| OFFER-2: отказ от цены, обе стороны видят `REJECTED` | `offer2RejectedPriceIsNotConfirmedForBothSides` |
| OFFER-3: бюджет 2000, предложение 2300 сохранено | `offer3AcceptedPriceIsKeptAboveClientBudget` |
| OFFER-4: два одновременных выбора, принят один | `offer4OnlyOneOfTwoSimultaneousSelectionsWins` |
| OFFER-5: отозванное предложение нельзя выбрать | `offer5WithdrawnOfferCannotBeAccepted` |
| OFFER-6: посторонний не меняет цену и не выбирает | `offer6StrangersCannotChangePriceOrChooseDriver` |
| Свой запрос, чужой тип авто, нет телефона | `ownPublicationAndWrongVehicleAreRejected` |
| Просроченная поездка закрывает ожидающий запрос | `expiredTripClosesWaitingParcelAndBlocksNewOnes` |
| 401, ошибки полей, деньги строкой | `OfferControllerTests` |

Вручную — через страницу подробностей из #6, когда #6, #8 и #10 будут в `main`: два аккаунта с телефонами, у водителя автомобиль; создать поездку с посылками или грузовую заявку и пройти сценарии из Issue #11 в двух браузерах (обычном и инкогнито).