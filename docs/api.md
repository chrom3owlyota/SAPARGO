# API SaparGO

[Функции приложения](prototype.md) · [Структура кода](structure.md)

Адреса, поля и правила запросов к бэку. Описана реализация этой ветки; неподключённые разделы перечислены в [frontend-connections.md](frontend-connections.md). Даты в примерах показывают формат: при отправке заменить их на подходящие текущие или будущие значения.

## 1. Общие правила

- Базовый путь `/api`; JSON в UTF-8. Вход - единственное исключение: форма `application/x-www-form-urlencoded`.
- ID - UUID в строковом формате; отсутствие объекта - 404 `not_found`.
- Автор и владелец автомобиля определяются по сессии. Если в TripCreateRequest передан `vehicleId`, он должен совпадать с автомобилем пользователя, иначе 403. Право на конкретный объект проверяется сервисом, а не только SecurityConfig.
- Неизвестные/недопустимые значения и неправильный JSON - 400. Конфликт с текущим состоянием - 409. Нет входа - 401. Нет права - 403. Приватные подробности обычно возвращают постороннему 404; списки и действия владельца могут возвращать 403. Правила конкретных операций указаны ниже.
- Успешное создание - 201 с объектом; чтение и изменение - 200 с объектом; вход/выход - 204 без тела. Физического удаления записей через API нет.
- Постраничные списки имеют форму `{"items":[],"page":0,"size":20,"totalElements":0}`. `page` от 0, `size` от 1 до 50, по умолчанию 20. «Мои»: `createdAt DESC, id DESC`. Поиск поездок и грузов: `departureAt ASC, id ASC`; порядок остальных списков указан в их разделах.
- Деньги - строки десятичного числа, например `"700.00"`; в бэке `BigDecimal`, в БД `numeric(12,2)`. Валюта KGS. Диапазон 0.00-9999999999.99, не более двух знаков; бесплатная перевозка допустима. Цена не округляется молча.
- Вес и грузоподъёмность - десятичные строки в кг, `numeric(12,3)`, больше 0, максимум 999999999.999. Координаты - JSON-числа, конечные: широта -90..90, долгота -180..180.
- `departureAt` - ISO 8601 с UTC+6: `2026-10-08T11:00:00+06:00`, в Java `OffsetDateTime`, в БД `timestamptz`. Принимать только смещение +06:00 и время в будущем при создании. Бэк выдаёт даты в зоне `Asia/Bishkek`. Фильтр `date=2026-10-08` означает сутки Бишкека. `createdAt`, `updatedAt` - такой же формат; задаёт бэк.
- Строки, кроме пароля, обрезаются по краям. Обязательные строки не могут состоять из пробелов. Пользовательский текст выводится как текст, без исполнения HTML.
- Клиент блокирует повторное нажатие во время отправки. Бэк отдельно защищает уникальность действующих заявок и повторные переходы статусов. Изменяющий запрос после сетевой ошибки автоматически не повторяется.

## 2. Сессия, CSRF, язык

Авторизация сессионная; браузер передаёт cookie сессии на том же адресе сайта. JWT и хранение токенов в localStorage не используются. Перед первым POST/PUT/PATCH получить GET `/api/csrf`, затем передавать полученный `token` в заголовке с именем `headerName`. CSRF нужен также для входа, регистрации и выхода.

После успешного входа, регистрации с автоматическим входом или выхода получить новый токен перед следующей записью. Клиент `frontend/src/api.ts` делает это сам. При `csrf_invalid` он сбрасывает кеш, но не повторяет действие за пользователя. Истёкшая сессия требует нового входа; введённые несекретные поля формы сохраняются.

Пользователей из БД загружает `DatabaseUserDetailsService`. Регистрация создаёт аккаунт и автомобиль в одной транзакции, открывает сессию и обновляет её идентификатор.

Пароль: 8-64 символа и не более 72 байт UTF-8 для BCrypt; без обрезания пробелов. `passwordConfirmation` должен совпадать. В ответах никогда нет пароля или его хеша. Email нормализуется в нижний регистр и уникален. При входе фронт отправляет нормализованный email; поиск в бэке также не зависит от регистра.

Язык - `ru`/`ky` (код кыргызского - `ky`, не `kg`). Для гостя по умолчанию `ru`, затем выбор, сохранённый в этом браузере. При регистрации сохраняется текущий выбор; после входа `/api/account` возвращает язык аккаунта. PATCH `/api/account/language` сохраняет смену для следующих входов. По стабильным кодам ошибок фронт выбирает текст RU/KY; текст пользователя автоматически не переводится.

## 3. Входные DTO

Все перечисленные поля обязательны, если явно не указано «необязательно». Поля ответа, ID владельцев и статусы в запросах не принимаются как источник прав или состояния.

| DTO | Поля и ограничения |
| --- | --- |
| `LocationRequest` | `label`: 1-255; `latitude`, `longitude`: координаты; `localityKey`: 1-100, стабильный ключ населённого пункта; `localityName`: 1-100, название для отображения. Поля берутся из выбранного результата карты, а не только из набранного текста |
| `VehicleRequest` | `type`: CAR/MINIVAN/PORTER/GAZELLE/TRUCK; `brand`, `model`, `color`: 1-100; `licensePlate`: 1-20; `passengerCapacity`: целое 0-60 без водителя, при отсутствии 0; `loadCapacityKg`, `bodyType`: обязательны для PORTER/GAZELLE/TRUCK, иначе null. Кузов OPEN/CLOSED/TENT/REFRIGERATED/OTHER |
| `RegisterRequest` | `name`: 1-100; `email`: корректный адрес ≤254; `password`, `passwordConfirmation`: правило выше; `language`: ru/ky; `phone`: необязательно для клиента, обязательно при автомобиле; `vehicle`: VehicleRequest или null. Клиент получает CLIENT, при автомобиле добавляется DRIVER |
| `PhoneUpdateRequest` | `phone`: международный формат `+` и 8-15 цифр, первая цифра ненулевая, например `+996700123456`; пробелы/скобки/дефисы фронт убирает перед отправкой |
| `LanguageUpdateRequest` | `language`: ru/ky |
| `NameUpdateRequest` | `name`: 1-100, как при регистрации |
| `TripCreateRequest` | `from`, `to`: LocationRequest; `departureAt`; `offeredSeats`: целое 0..passengerCapacity автомобиля; `pricePerPassenger`: деньги, обязательно при offeredSeats > 0, при нуле мест сохраняется null; `vehicleId`: необязательно, только собственный автомобиль; `allowsParcels`, `allowsBaggage`: boolean, по умолчанию false; `allowsPickupAtAddress`, `pickupArea`, `allowsSmallCargo`: правила раздела 15; `comment`: необязательно ≤1000. Есть хотя бы место или allowsParcels=true |
| `CargoRequestCreateRequest` | `from`, `to`, `departureAt`; `vehicleType`: PORTER/GAZELLE/TRUCK; `cargoType`: 1-200; `weightKg`; `dimensions`: 1-1000, например размеры нескольких предметов в см; `budget`: деньги; `loaders`: 0-3, по умолчанию 0; `comment`: необязательно ≤1000 |
| `SeatsUpdateRequest` | `offeredSeats`: целое 0..вместимость авто, не ниже числа подтверждённых пассажиров; если offeredSeats > 0, в поездке уже должна быть цена за место |
| `ParcelCreateRequest` | `description`: 1-1000; подсказка формы просит указать тип, вес и размеры |
| `PriceRequest` | `price`: деньги, общая стоимость перевозки |
| `CargoOfferCreateRequest` | `price`: деньги; `comment`: необязательно ≤1000; автомобиль определяется по владельцу |

Для операций без полей тело не нужно. Одно пассажирское участие всегда равно одному месту, поле `seats` в запросе не используется. Телефон обязателен до создания публикации, любой заявки или предложения. Нет телефона - 409 `phone_required`; нет автомобиля для действия водителя - 409 `vehicle_required`.

## 4. Ответы

`LocationResponse` повторяет поля LocationRequest. `VehicleResponse` содержит `id` и все поля VehicleRequest; полный ответ доступен владельцу. `PublicVehicleResponse` содержит `id`, `type`, `brand`, `model`, `color`, `passengerCapacity`, `loadCapacityKg`, `bodyType`, без госномера. `UserSummaryResponse`: только `id`, `name`.

| DTO | Поля |
| --- | --- |
| `AccountResponse` | `id`, `name`, `email`, `phone` (null допустим), `roles` (массив CLIENT/DRIVER), `language`, `vehicle` (VehicleResponse или null) |
| `TripResponse` | `id`, `driver` (UserSummaryResponse), `vehicle` (PublicVehicleResponse), `from`, `to`, `departureAt`, `offeredSeats`, `availableSeats`, `pricePerPassenger`, `allowsParcels`, `allowsBaggage`, `allowsPickupAtAddress`, `pickupArea`, `allowsSmallCargo`, `comment`, `status`, `acceptingRequests` (boolean), `createdAt`, `updatedAt` |
| `CargoRequestResponse` | `id`, `client` (UserSummaryResponse), `from`, `to`, `departureAt`, `vehicleType`, `cargoType`, `weightKg`, `dimensions`, `budget`, `loaders`, `comment`, `status`, `acceptingOffers` (boolean), `createdAt`, `updatedAt` |
| `PassengerRequestResponse` | `id`, `tripId`, `passenger` (UserSummaryResponse), `status`, `agreedPrice` (null до подтверждения), `canReview`, `myReview`, `createdAt`, `updatedAt` |
| `ParcelRequestResponse` | `id`, `tripId`, `sender` (UserSummaryResponse), `description`, `price` (null до цены), `status`, `canReview`, `myReview`, `createdAt`, `updatedAt` |
| `CargoOfferResponse` | `id`, `cargoRequestId`, `driver` (UserSummaryResponse), `vehicle` (PublicVehicleResponse), `price`, `comment`, `status`, `canReview`, `myReview`, `createdAt`, `updatedAt` |
| `TransportContactsResponse` | `client`: объект id/name/phone; `driver`: объект id/name/phone; `licensePlate`: строка |
| `PublicUserResponse` | `id`, `name`, `registeredAt`, `vehicle` (`{"type","brand"}` или null), `completedTransports` (целое ≥ 0), `rating` (число или null), `reviewsCount` (целое ≥ 0). Подробности в разделе 12 |

Поиск поездок и грузов возвращает страницу TripResponse или CargoRequestResponse. «Мои» возвращает те же DTO, включая закрытые записи. Списки заявок возвращают страницу соответствующего Response, не смешанный массив разных типов. Публичные подробности не включают телефоны, email, списки пассажиров или предложения других водителей. Приватные списки загружаются отдельными запросами.

Контакты доступны только двум сторонам подтверждённой или завершённой перевозки. В отменённых, отклонённых и ожидающих записях контакты через API не выдаются. Для груза контакт привязан к принятому предложению и состоянию родительской заявки. Ограничения изменения автомобиля перечислены в разделе 12. После завершения или отмены записи показывают текущие данные автомобиля: отдельная копия данных для истории не хранится.

## 5. Операции аккаунта

Все изменяющие операции требуют CSRF. В столбце «Ответ» указаны HTTP-код и точная схема из раздела 4 либо полный короткий пример. Общие ошибки из раздела 9 применимы ко всем адресам.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/csrf` | Все; без полей | 200 `{"headerName":"X-CSRF-TOKEN","token":"..."}` | - |
| POST `/api/auth/register` | Гость; RegisterRequest | 201 AccountResponse, сразу авторизован | 409 email_taken; 400 validation_failed/password_mismatch |
| POST `/api/auth/login` | Гость; поля формы email/password | 204 | 401 invalid_credentials |
| POST `/api/auth/logout` | Текущая сессия, без полей | 204 | 403 csrf_invalid |
| GET `/api/account` | Вошедший; без полей | 200 AccountResponse | 401 authentication_required |
| PATCH `/api/account/phone` | Вошедший; PhoneUpdateRequest | 200 AccountResponse | 400 validation_failed |
| PATCH `/api/account/language` | Вошедший; LanguageUpdateRequest | 200 AccountResponse | 400 validation_failed |
| GET `/api/account/vehicle` | Вошедший; без полей | 200 VehicleResponse | 404 not_found, если авто нет |
| POST `/api/account/vehicle` | Вошедший клиент с телефоном; VehicleRequest | 201 VehicleResponse; добавляется DRIVER | 409 vehicle_already_exists/phone_required |
| PATCH `/api/account/name` | Вошедший; NameUpdateRequest | 200 AccountResponse | 400 validation_failed |
| PUT `/api/account/vehicle` | Вошедший владелец автомобиля; VehicleRequest | 200 VehicleResponse | 409 vehicle_required/vehicle_in_use; 400 validation_failed |
| GET `/api/users/{id}` | Все; ID пользователя | 200 PublicUserResponse | 404 not_found |

Email и пароль через API не меняются. Телефон для подтверждённой перевозки берётся из текущего аккаунта; смена телефона обновляет контакт, но не маршрут или цену. Правила изменения автомобиля и публичного профиля - в разделе 12.

Пример JSON регистрации находится в [account-auth.md](account-auth.md).

## 6. Публикации и поиск

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/trips` | Все; фильтры ниже | 200 страница TripResponse | 400 invalid_request |
| GET `/api/trips/{id}` | Все; ID поездки | 200 TripResponse | 404 not_found |
| POST `/api/trips` | Водитель с телефоном; TripCreateRequest | 201 TripResponse | 409 vehicle_required/phone_required; 400 validation_failed |
| GET `/api/my/trips` | Вошедший; scope/page/size | 200 страница своих TripResponse | 401 authentication_required; 400 invalid_request |
| PATCH `/api/trips/{id}/seats` | Только водитель этой поездки; SeatsUpdateRequest | 200 TripResponse с новыми offeredSeats/availableSeats | 409 seats_below_confirmed/publication_closed/price_required |
| POST `/api/trips/{id}/cancel` | Только водитель; без тела | 200 TripResponse, status=CANCELLED | 409 invalid_state |
| POST `/api/trips/{id}/complete` | Только водитель; без тела | 200 TripResponse, status=COMPLETED | 409 invalid_state |
| GET `/api/cargo-requests` | Все; фильтры ниже | 200 страница CargoRequestResponse | 400 invalid_request |
| GET `/api/cargo-requests/{id}` | Все; ID заявки | 200 CargoRequestResponse | 404 not_found |
| GET `/api/directions/popular` | Все; без параметров | 200 PopularDirectionsResponse, до 8 направлений | - |
| POST `/api/cargo-requests` | Клиент с телефоном; CargoRequestCreateRequest | 201 CargoRequestResponse | 409 phone_required; 400 validation_failed |
| GET `/api/my/cargo-requests` | Вошедший; scope/page/size | 200 страница своих CargoRequestResponse | 401 authentication_required; 400 invalid_request |
| POST `/api/cargo-requests/{id}/cancel` | Автор либо выбранный водитель; без тела | 200 CargoRequestResponse, status=CANCELLED | 409 invalid_state |
| POST `/api/cargo-requests/{id}/complete` | Только выбранный водитель; без тела | 200 CargoRequestResponse, status=COMPLETED | 409 invalid_state |

Фильтры поездок: `mode=passenger|parcel` (по умолчанию `passenger`), `fromLocalityKey`, `toLocalityKey`, `date`, `minSeats`, `maxPrice`, `vehicleType`, `smallCargo`, `page`, `size`. Фильтры грузовых заявок: `fromLocalityKey`, `toLocalityKey`, `date`, `vehicleType`, `page`, `size`. Фильтры необязательны для начальной ленты, заданные применяются совместно. Интерфейс позволяет искать с незаполненными фильтрами. Ключи населённых пунктов кодируются через `URLSearchParams`. Груз ищется по населённым пунктам, а не точным адресам; тип транспорта совпадает с фильтром.

Параметры GET `/api/trips`:

| Параметр | Допустимые значения | Применение |
| --- | --- | --- |
| `minSeats` | Целое число от `1` и выше | Только `mode=passenger`; выбирает поездки, где свободных мест не меньше значения. Свободные места вычисляются как `offeredSeats` минус подтверждённые заявки пассажиров. |
| `maxPrice` | Неотрицательное десятичное число, максимум 2 знака после точки, например `600`, `600.5`, `600.00` | Только `mode=passenger`; цена за одного пассажира должна быть не выше значения. |
| `vehicleType` | `CAR`, `MINIVAN`, `PORTER`, `GAZELLE`, `TRUCK` | `mode=passenger` и `mode=parcel`; фильтрует по типу автомобиля поездки. |

Параметры `minSeats` и `maxPrice` не поддерживаются в режиме `parcel`; передача этих параметров в режиме `parcel` возвращает `400 invalid_request`. Для `vehicleType` регистр имеет значение. Неверный формат, значение вне допустимого диапазона или неизвестный тип транспорта возвращает `400 invalid_request`. Отсутствующий параметр не ограничивает выдачу. Быстрые даты «Сегодня» и «Завтра» в форме вычисляются по часовому поясу `Asia/Bishkek` (UTC+06:00), а выбор даты вручную остаётся доступен.

Пример запроса с несколькими фильтрами: GET `/api/trips?mode=passenger&fromLocalityKey=example%3Ab%3Ag&toLocalityKey=example%3An%3Ag&date=2026-10-15&minSeats=4&maxPrice=600&vehicleType=MINIVAN`. Запрос GET `/api/trips?minSeats=abc` возвращает `400` и `{"status":400,"code":"invalid_request","fieldErrors":{}}`. Успешный запрос возвращает страницу с `TripResponse`; пустой результат - 200 `{"items":[],"page":0,"size":20,"totalElements":0}`.

Активная лента исключает прошедшее время и закрытые публикации. Для passenger нужны availableSeats > 0, для parcel - allowsParcels=true независимо от числа мест. Cargo - только OPEN до departureAt. В деталях старые записи доступны по ссылке, но действия ограничены статусом/временем.

### Популярные направления

GET `/api/directions/popular` возвращает до 8 направлений по числу публикаций, созданных за последние 30 дней. Учитываются поездки PUBLISHED и грузовые заявки OPEN с заполненными ключами населённых пунктов. Группировка идёт по from.localityKey и to.localityKey; при равном количестве сортировка идёт по этим ключам. Названия возвращаются как сохранены в публикации, без перевода.

Пример ответа:

```json
{
  "items": [
    {
      "from": { "localityKey": "kg:bishkek", "localityName": "Бишкек" },
      "to": { "localityKey": "kg:naryn", "localityName": "Нарын" },
      "publicationCount": 4
    }
  ]
}
```

Если подходящих направлений нет, возвращается `200 {"items":[]}`. Дата для фильтра в поиске, открываемого по нажатию на популярное направление, выбирается клиентом по часовому поясу `Asia/Bishkek`.

Публикации нельзя редактировать целиком. Уменьшение/увеличение предлагаемых мест выполняется до отправления в PUBLISHED; менять исходную цену/точки/автомобиль/время нельзя. Повторная отмена уже отменённой записи возвращает её без повторных изменений; отмена завершённой - 409. Повторное завершение завершённой возвращает её; завершение отменённой - 409. Завершение доступно водителю после фактической перевозки; автоматическая отметка по часам не ставится.

## 7. Заявки и предложения

Чтение отдельной заявки и её контактов доступно только её участникам. Водитель поездки видит все её заявки; клиент - только свою через ID или список «Мои». Автор груза видит все предложения; водитель - своё. Посторонним приватная запись возвращает 404.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| POST `/api/trips/{tripId}/passenger-requests` | Клиент с телефоном, не водитель этой поездки; без тела | 201 PassengerRequestResponse, PENDING | 409 duplicate_request/no_seats/publication_closed/phone_required; 403 self_request |
| GET `/api/trips/{tripId}/passenger-requests` | Водитель поездки; page/size | 200 страница PassengerRequestResponse | 403 forbidden |
| GET `/api/my/passenger-requests` | Клиент; scope/page/size | 200 страница своих PassengerRequestResponse | 401 authentication_required; 400 invalid_request |
| GET `/api/passenger-requests/{id}` | Участники; без тела | 200 PassengerRequestResponse | 404 not_found |
| POST `/api/passenger-requests/{id}/confirm` | Водитель поездки; без тела | 200 PassengerRequestResponse, CONFIRMED и agreedPrice | 409 no_seats/publication_closed/invalid_state |
| POST `/api/passenger-requests/{id}/reject` | Водитель; без тела | 200 PassengerRequestResponse, REJECTED | 409 invalid_state |
| POST `/api/passenger-requests/{id}/cancel` | Пассажир или водитель; без тела | 200 PassengerRequestResponse, CANCELLED | 409 invalid_state |
| GET `/api/passenger-requests/{id}/contacts` | Участники после подтверждения; без тела | 200 TransportContactsResponse | 409 contacts_unavailable |
| POST `/api/trips/{tripId}/parcel-requests` | Отправитель с телефоном, не водитель; ParcelCreateRequest | 201 ParcelRequestResponse, WAITING_PRICE | 409 parcels_not_allowed/publication_closed/phone_required; 403 self_request |
| GET `/api/trips/{tripId}/parcel-requests` | Водитель поездки; page/size | 200 страница ParcelRequestResponse | 403 forbidden |
| GET `/api/my/parcel-requests` | Отправитель; scope/page/size | 200 страница своих ParcelRequestResponse | 401 authentication_required; 400 invalid_request |
| GET `/api/parcel-requests/{id}` | Участники; без тела | 200 ParcelRequestResponse | 404 not_found |
| POST `/api/parcel-requests/{id}/quote` | Водитель; PriceRequest | 200 ParcelRequestResponse, PRICE_OFFERED | 409 invalid_state/publication_closed |
| POST `/api/parcel-requests/{id}/accept` | Отправитель; без тела | 200 ParcelRequestResponse, CONFIRMED | 409 invalid_state/publication_closed |
| POST `/api/parcel-requests/{id}/reject` | Водитель до цены или отправитель после цены; без тела | 200 ParcelRequestResponse, REJECTED | 409 invalid_state |
| POST `/api/parcel-requests/{id}/cancel` | Участники; без тела | 200 ParcelRequestResponse, CANCELLED | 409 invalid_state |
| GET `/api/parcel-requests/{id}/contacts` | Участники после подтверждения; без тела | 200 TransportContactsResponse | 409 contacts_unavailable |
| POST `/api/cargo-requests/{cargoRequestId}/offers` | Водитель с телефоном/авто, не автор; CargoOfferCreateRequest | 201 CargoOfferResponse, PENDING | 409 duplicate_offer/publication_closed/vehicle_required/phone_required/vehicle_type_mismatch; 403 self_request |
| GET `/api/cargo-requests/{cargoRequestId}/offers` | Автор заявки; page/size | 200 страница CargoOfferResponse | 403 forbidden |
| GET `/api/my/cargo-offers` | Водитель; scope/page/size | 200 страница своих CargoOfferResponse | 401 authentication_required; 400 invalid_request |
| GET `/api/cargo-offers/{id}` | Водитель предложения или автор заявки; без тела | 200 CargoOfferResponse | 404 not_found |
| POST `/api/cargo-offers/{id}/accept` | Автор заявки; без тела | 200 CargoOfferResponse, ACCEPTED; родитель DRIVER_SELECTED | 409 driver_already_selected/publication_closed/invalid_state |
| POST `/api/cargo-offers/{id}/withdraw` | Водитель предложения; без тела | 200 CargoOfferResponse, WITHDRAWN | 409 invalid_state |
| GET `/api/cargo-offers/{id}/contacts` | Участники принятого предложения; без тела | 200 TransportContactsResponse | 409 contacts_unavailable |

После изменения заявки интерфейс обновляет её и родительскую публикацию, получая актуальные места и статус от бэка.

## 8. Статусы и атомарные изменения

| Объект | Значения enum и переходы |
| --- | --- |
| Trip | PUBLISHED → COMPLETED или CANCELLED |
| PassengerRequest | PENDING → CONFIRMED/REJECTED/CANCELLED/CLOSED; CONFIRMED → COMPLETED/CANCELLED |
| ParcelRequest | WAITING_PRICE → PRICE_OFFERED/REJECTED/CANCELLED/CLOSED; PRICE_OFFERED → CONFIRMED/REJECTED/CANCELLED/CLOSED; CONFIRMED → COMPLETED/CANCELLED |
| CargoRequest | OPEN → DRIVER_SELECTED/CANCELLED; DRIVER_SELECTED → COMPLETED/CANCELLED |
| CargoOffer | PENDING → ACCEPTED/NOT_SELECTED/WITHDRAWN; ACCEPTED сохраняется как результат выбора, дальнейшее состояние перевозки читается из CargoRequest |

Статусы самостоятельных посылок, заявок пассажиров и свободного транспорта описаны в разделах 13, 14 и 17.

Коды статусов одинаковы для обоих языков. Подписи находятся в `frontend/src/i18n`.

- Pending не резервирует место. Подтверждение атомарно проверяет поездку/время/места и занимает одно. `availableSeats = offeredSeats - число CONFIRMED` для действующей поездки; отмена подтверждённой заявки не может увеличить offeredSeats. Для завершённой истории учитываются также COMPLETED участия, чтобы не показывать искусственно свободные места.
- Один клиент не может иметь две PENDING/CONFIRMED заявки на одну поездку. Это проверяется транзакцией и частичным уникальным индексом БД. Повторное подтверждение уже CONFIRMED - 200 без нового списания; другие недопустимые переходы - 409.
- Повторная отмена CANCELLED - 200 без изменений. REJECTED/CLOSED/COMPLETED не превращаются в CANCELLED. В транзакции отмены поездки PENDING/CONFIRMED и незавершённые посылки отменяются; закрытые ранее сохраняются. При завершении подтверждённые получают COMPLETED, ожидающие - CLOSED.
- До departureAt разрешены создание и подтверждение. После времени PENDING пассажиры и WAITING_PRICE/PRICE_OFFERED посылки получают CLOSED. Срок проверяется при чтении и действиях с заявками. Подтверждённые остаются до отмены/завершения.
- У груза нет дополнительного enum CLOSED: после departureAt `acceptingOffers=false`, ожидающие предложения получают NOT_SELECTED. OPEN может сохраняться как историческое состояние «исполнитель не выбран», но не попадает в активную ленту.
- Один водитель имеет не более одного PENDING/ACCEPTED предложения на грузовую заявку. При выборе одного предложения атомарно меняются оно, CargoRequest и остальные PENDING → NOT_SELECTED. Одновременный второй выбор - 409 driver_already_selected. Повторный выбор того же принятого предложения - 200 без изменений. Отзыв только PENDING, повтор WITHDRAWN - 200. Для выбранного водителя отмена выполняется через родительскую грузовую заявку.
- Автомобиль предложения должен совпадать с требуемым типом. Вес/габариты/кузов видны водителю; автоматического расчёта размещения нет.
- Посылка не меняет пассажирские места. Цену можно предложить один раз в WAITING_PRICE; затем отправитель принимает или отклоняет её. После согласования цена сохраняется неизменной.
- Изменение мест или исполнителя выполняется в транзакции. Порядок блокировок: сначала родительская поездка или грузовая заявка, затем зависимая запись.

## 9. Ошибки

```json
{"status":400,"code":"validation_failed","fieldErrors":{"email":"invalid_email","from.label":"required"}}
```

```json
{"status":409,"code":"no_seats","fieldErrors":{}}
```

Все ошибки используют эту форму: `status` соответствует HTTP, `code` - стабильный код, `fieldErrors` всегда объект (может быть пустым). Исключения SQL/Java и стек не отправляются браузеру.

Коды профиля: `vehicle_in_use` - автомобиль нельзя изменить, пока он используется в действующей перевозке (раздел 12).

Общие коды: `invalid_request`, `validation_failed`, `authentication_required`, `invalid_credentials`, `csrf_invalid`, `forbidden`, `not_found`, `method_not_allowed`, `unsupported_media_type`, `internal_error`. Коды fieldErrors: `required`, `invalid_email`, `invalid_length`, `out_of_range`, `invalid_precision`, `must_be_future`, `invalid`. Фронт переводит их на RU/KY и имеет общий текст для неизвестного кода. Ошибки API-клиента: `network_error`, `invalid_response`, `request_failed`.

Запрос без CSRF может получить 403 до проверки сессии; это ожидаемый порядок фильтров.

## 10. Карта

Автоподсказки адресов используют Photon, ручной поиск по кнопке использует Nominatim, маршруты строит OSRM. Ключ населённого пункта одинаков для его адресов и обоих языков; правила ключей и настройки описаны в [maps.md](maps.md).

| Метод и адрес | Запрос | Успех | Ошибки |
| --- | --- | --- | --- |
| GET `/api/maps/places` | Все; `q`: 2-200 символов, `language`: ru/ky (по умолчанию ru), `suggest=true` для подсказок (по умолчанию false) | 200 `{"items":[LocationResponse]}`, максимум 10; пустой список, если нет совпадений | 400 invalid_request; 503 map_unavailable; 429 map_rate_limited |
| GET `/api/maps/route` | Все; `fromLatitude`, `fromLongitude`, `toLatitude`, `toLongitude`: координаты | 200 `{"geometry":{"type":"LineString","coordinates":[[74.5698,42.8746],[75.9911,41.4287]]},"distanceMeters":310000,"durationSeconds":18000}` | 422 route_not_found; 503 map_unavailable; 429 map_rate_limited |

Пример geometry показывает только формат: реальный ответ содержит все точки автомобильного маршрута поставщика, а не две точки прямой линии. В GeoJSON сначала долгота, затем широта. Distance/duration - неотрицательные числа. Карту отображает `frontend/src/components/RouteMap.tsx`. Лимиты запросов, таймауты и кеш описаны в [maps.md](maps.md). Произвольные URL поставщика из браузера бэк не принимает.

При сохранении публикации достаточно обеих LocationRequest; геометрию хранить не требуется. При сбое маршрута в подробностях остаются названия сохранённых точек и сообщение об ошибке.

## 11. Рейтинг и отзывы

Отзыв оставляет участник завершённой перевозки своему попутчику или исполнителю. Для пассажира и посылки нужна завершённая заявка, для груза - завершённая заявка с выбранным водителем. Водитель оценивает каждого пассажира или отправителя отдельно.

| Метод и адрес | Доступ | Результат |
| --- | --- | --- |
| POST `/api/passenger-requests/{id}/reviews` | Пассажир или водитель | Созданный отзыв, 201 |
| POST `/api/parcel-requests/{id}/reviews` | Отправитель или водитель | Созданный отзыв, 201 |
| POST `/api/cargo-requests/{id}/reviews` | Клиент или выбранный водитель | Созданный отзыв, 201 |
| GET `/api/passenger-requests/{id}/review` | Пассажир или водитель | Возможность оставить отзыв и свой отзыв |
| GET `/api/parcel-requests/{id}/review` | Отправитель или водитель | Возможность оставить отзыв и свой отзыв |
| GET `/api/cargo-requests/{id}/review` | Клиент или выбранный водитель | Возможность оставить отзыв и свой отзыв |
| GET `/api/users/{id}/reviews?page=0&size=20` | Все | Отзывы о пользователе и рейтинг |
| GET `/api/reviews/ratings?userIds={uuid},{uuid}` | Все | Рейтинги пользователей, до 50 ID |

Создание: `{"rating":5,"text":"Всё прошло хорошо"}`. Оценка - обязательное целое число от 1 до 5. Текст необязательный, до 1000 символов; пробелы по краям удаляются, пустая строка сохраняется как `null`. Текст выводится без исполнения HTML и автоматически не переводится. Редактирование и удаление не предусмотрены.

Ответ: `{"id":"uuid","author":{"id":"uuid","name":"Имя"},"rating":5,"text":"Всё прошло хорошо","createdAt":"2026-10-13T15:00:00+06:00"}`. Закрытых сведений о пользователях и перевозке в отзыве нет.

**Состояние в заявках.** Приватные ответы `PassengerRequestResponse`, `ParcelRequestResponse` и `CargoOfferResponse` содержат `canReview` и `myReview`. Поля есть в подробностях, списках «Мои», списках для водителя или заказчика и ответах на действия с заявкой. До отзыва: `"canReview":true,"myReview":null`; после отправки - `false` и объект своего отзыва. Чужой отзыв в `myReview` не возвращается.

Для незавершённых, отменённых и отклонённых заявок, а также для оценки себя `canReview=false`. У груза поля относятся к выбранному предложению: остальные предложения возвращают `false` и `null`. Создание отзыва при этом использует ID грузовой заявки, а не предложения. В публичные ответы поездки и грузовой заявки персональное состояние не добавляется.

Отдельный `GET .../review` позволяет обновить состояние, например после потерянного ответа на отправку. Формат: `{"canReview":true,"recipient":{"id":"uuid","name":"Имя"},"myReview":null}`. Для обычного показа кнопки достаточно данных из заявки.

**Список и рейтинг.** Формат: `{"items":[],"page":0,"size":20,"totalElements":0,"rating":{"average":null,"count":0}}`. Правила страниц общие для API, сортировка `createdAt DESC, id DESC`. Среднее считается по всем полученным оценкам, округляется до одного знака, половины вверх. Без отзывов `average=null`, `count=0`; интерфейс показывает «Нет оценок».

Ответ пакетного запроса: `[{"userId":"uuid","average":4.5,"count":2}]`. Неизвестный пользователь - 404 `not_found`; пустой список ID или больше 50 - 400 `invalid_request`.

| Ошибка создания | HTTP и код |
| --- | --- |
| Нет входа | 401 `authentication_required` |
| Посторонний участник | 403 `forbidden` |
| Оценка себя | 403 `self_review` |
| Незавершённая или отменённая перевозка | 409 `invalid_state` |
| Повтор, в том числе одновременная отправка | 409 `review_exists` |
| Неверная оценка или длина текста | 400 `validation_failed`, ошибки в `fieldErrors.rating` или `fieldErrors.text` |
| Неправильный JSON | 400 `invalid_request` |

Адреса отзывов возвращают 403 для чужой существующей перевозки.

Во фронте рейтинг показывает `components/RatingBadge.tsx`, список и форму отзыва содержит `components/Reviews.tsx`. Отзывы по самостоятельным посылкам, заявкам пассажиров и свободному транспорту ещё не подключены.

## 12. Профиль, публичный профиль и «Мои»

### Изменение имени и автомобиля

PATCH `/api/account/name` меняет только имя; правила длины и обрезки пробелов те же, что при регистрации. Ответ - обновлённый AccountResponse. Новое имя сразу видно во всех публикациях и заявках, потому что UserSummaryResponse читает имя из аккаунта.

PUT `/api/account/vehicle` полностью заменяет данные автомобиля по правилам VehicleRequest. Если автомобиля нет - 409 `vehicle_required`; добавить его можно через POST. Если автомобиль используется в действующей перевозке - 409 `vehicle_in_use`, данные не меняются. Автомобиль считается используемым, если у владельца есть:

| Запись | Условие |
| --- | --- |
| Поездка | status = PUBLISHED и departureAt позже текущего времени |
| Предложение по грузу | status = PENDING, родительская заявка OPEN и departureAt позже текущего времени |
| Предложение по грузу | status = ACCEPTED, родительская заявка DRIVER_SELECTED |
| Свободный транспорт | status = OPEN и availableUntil позже текущего времени |
| Запрос на свободный транспорт | status = ACCEPTED, независимо от снятия объявления или окончания его периода |

Проверка и изменение выполняются в одной транзакции.

### Публичный профиль

GET `/api/users/{id}` доступен без входа. Пример ответа:

```json
{"id":"2c4e8a91-5b6d-4f20-a7c3-91d2e5f6a8b4","name":"Азамат","registeredAt":"2026-10-01T12:00:00+06:00","vehicle":{"type":"CAR","brand":"Toyota"},"completedTransports":3,"rating":null,"reviewsCount":0}
```

| Поле | Значение |
| --- | --- |
| `id`, `name` | Как в UserSummaryResponse |
| `registeredAt` | `createdAt` аккаунта, формат дат из раздела 1 |
| `vehicle` | `type` и `brand` автомобиля либо null. Модель, цвет и госномер не выдаются |
| `completedTransports` | Количество выполненных перевозок по правилу ниже |
| `rating` | Средняя полученная оценка 1.0-5.0 с одним знаком после запятой либо null, если оценок нет. Расчёт общий с API отзывов из раздела 11 |
| `reviewsCount` | Количество полученных отзывов; 0, если отзывов нет |

Email, телефон, госномер, язык и роли в публичный профиль не входят. Несуществующий ID - 404 `not_found`.

`completedTransports` = число поездок пользователя как водителя со статусом COMPLETED + число грузовых заявок со статусом COMPLETED, где пользователь - водитель принятого предложения (CargoOffer ACCEPTED) + число собственных грузовых заявок пользователя со статусом COMPLETED. Каждая запись учитывается один раз, даже если в поездке было несколько пассажиров и посылок. Участие пассажира и отправка посылки в счётчик не входят.

### Активные и завершённые записи в «Моих»

Адреса `/api/my/trips`, `/api/my/cargo-requests`, `/api/my/passenger-requests`, `/api/my/parcel-requests`, `/api/my/cargo-offers` принимают параметр `scope`:

- `scope=active` - только действующие записи;
- `scope=history` - только завершённые;
- без параметра - все записи;
- другое значение - 400 `invalid_request`.

Фильтр применяется в бэке до разбиения на страницы, поэтому `totalElements` считается по отфильтрованному списку. Сортировка та же: `createdAt DESC, id DESC`.

| Запись | active | history |
| --- | --- | --- |
| Trip | PUBLISHED | COMPLETED, CANCELLED |
| CargoRequest | OPEN с departureAt позже текущего времени; DRIVER_SELECTED | COMPLETED, CANCELLED; OPEN с прошедшим departureAt (исполнитель не выбран) |
| PassengerRequest | PENDING, CONFIRMED | COMPLETED, CANCELLED, REJECTED, CLOSED |
| ParcelRequest | WAITING_PRICE, PRICE_OFFERED, CONFIRMED | COMPLETED, CANCELLED, REJECTED, CLOSED |
| CargoOffer | PENDING; ACCEPTED, если родительская заявка DRIVER_SELECTED | NOT_SELECTED, WITHDRAWN; ACCEPTED, если родительская заявка COMPLETED или CANCELLED |

Опубликованная поездка с прошедшим временем отправления остаётся активной, пока водитель не отметит её завершённой или отменённой. Перед фильтрацией выполняется та же проверка времени, что и при чтении: ожидающие заявки прошедших поездок получают CLOSED и попадают в history.

## 13. Самостоятельные заявки на посылку

`ParcelOrder` публикуется отдельно от поездки. `ParcelRequest` по-прежнему относится к конкретной поездке. Сценарий интерфейса описан в [parcel-orders.md](parcel-orders.md).

### Создание и поиск

| Метод и адрес | Доступ и запрос | Ответ |
| --- | --- | --- |
| POST `/api/parcel-orders` | Вошедший с телефоном; ParcelOrderCreateRequest | 201 ParcelOrderResponse |
| GET `/api/parcel-orders` | Все; fromLocalityKey, toLocalityKey, date, page, size | Страница ParcelOrderResponse |
| GET `/api/parcel-orders/{id}` | Все | ParcelOrderResponse |
| GET `/api/my/parcel-orders` | Автор; page, size | Страница своих ParcelOrderResponse |
| POST `/api/parcel-orders/{id}/cancel` | Автор или выбранный водитель | ParcelOrderResponse |
| POST `/api/parcel-orders/{parcelOrderId}/complete` | Выбранный водитель | ParcelOfferResponse принятого предложения |

Все ответы без явно указанного кода имеют HTTP 200. Создание требует телефон, автомобиль не нужен.

| Поле ParcelOrderCreateRequest | Правило |
| --- | --- |
| `from`, `to` | Обязательные LocationRequest |
| `category` | DOCUMENTS, CLOTHES, PHONE, PARTS, BOX, FOOD или OTHER |
| `description` | Непустой текст до 1000 символов |
| `weightKg` | От 0.001 до 999999999.999, до 3 знаков после точки |
| `dimensions` | Необязательно; до 200 символов |
| `date` | YYYY-MM-DD; сегодня или позже по Бишкеку |
| `budget` | Деньги, включая нулевой бюджет |

`ParcelOrderResponse`: `id`, `sender` (id/name), `from`, `to`, `category`, `description`, `weightKg`, `dimensions`, `date`, `budget`, `status`, `active`, `createdAt`, `updatedAt`. Дата не содержит времени; деньги и вес выдаются строками.

Поиск возвращает OPEN с датой не раньше сегодняшней. Фильтры необязательны, применяются совместно; `date` означает точное совпадение. Сортировка: date ASC, id ASC. «Мои» возвращает все записи автора, createdAt DESC, id DESC; параметра `scope` у этого адреса нет.

### Предложения водителей

| Метод и адрес | Доступ и запрос | Ответ |
| --- | --- | --- |
| POST `/api/parcel-orders/{parcelOrderId}/offers` | Водитель с телефоном и автомобилем; ParcelOfferCreateRequest | 201 ParcelOfferResponse |
| GET `/api/parcel-orders/{parcelOrderId}/offers` | Автор посылки; page, size | Страница ParcelOfferResponse |
| GET `/api/my/parcel-offers` | Водитель; scope, page, size | Страница своих ParcelOfferResponse |
| GET `/api/parcel-offers/{id}` | Участники | ParcelOfferResponse |
| POST `/api/parcel-offers/{id}/accept` | Автор посылки | ParcelOfferResponse |
| POST `/api/parcel-offers/{id}/withdraw` | Водитель предложения | ParcelOfferResponse |
| GET `/api/parcel-offers/{id}/contacts` | Участники выбранной перевозки | TransportContactsResponse |

`ParcelOfferCreateRequest`: обязательные `price` и `pickupAt`, необязательный `comment` до 1000 символов. Время забора должно быть в будущем, а его дата по Бишкеку не позже даты доставки. Фронт отправляет ISO 8601 со смещением +06:00.

`ParcelOfferResponse`: `id`, `parcelOrderId`, `driver`, `vehicle` (PublicVehicleResponse), `price`, `pickupAt`, `comment`, `status`, `createdAt`, `updatedAt`.

Статусы посылки: OPEN, DRIVER_SELECTED, COMPLETED, CANCELLED. Статусы предложения: PENDING, ACCEPTED, NOT_SELECTED, WITHDRAWN. Выбор переводит посылку в DRIVER_SELECTED, одно предложение в ACCEPTED, остальные ожидающие в NOT_SELECTED. Поле `active` относится к приёму новых предложений и становится false после выбора водителя.

Водитель не предлагает перевозку своей посылки и не создаёт второе действующее предложение. Автор или выбранный водитель отменяет перевозку, выбранный водитель завершает её. При завершении адрес возвращает принятое предложение, поэтому состояние самой посылки нужно перечитать. У завершённой посылки отмена запрещена. Просроченную OPEN отменить нельзя; повторная отмена CANCELLED не меняет запись.

Контакты выдаются участникам принятого предложения при DRIVER_SELECTED или COMPLETED. Отозвать можно ожидающее предложение по действующей посылке. Повторный отзыв WITHDRAWN и повторное принятие ACCEPTED возвращают текущее состояние.

`scope=active` для своих предложений включает PENDING и ACCEPTED с посылкой DRIVER_SELECTED; остальные попадают в history. При чтении ожидающие предложения по просроченным посылкам закрываются как NOT_SELECTED.

Основные ошибки: 403 `self_request` или `forbidden`; 409 `phone_required`, `vehicle_required`, `duplicate_offer`, `publication_closed`, `parcel_driver_already_selected`, `invalid_state`, `contacts_unavailable`. Посторонний при чтении предложения по ID или его контактов получает 404. Неверное время забора: 400 `validation_failed`, `pickupAt: invalid`.

## 14. Заявки «Мне нужно ехать»

`RideRequest` создаётся пассажиром без привязки к поездке. Бронирование места в поездке использует отдельный `PassengerRequest`.

| Метод и адрес | Доступ и запрос | Ответ |
| --- | --- | --- |
| POST `/api/ride-requests` | Вошедший с телефоном; RideRequestCreateRequest | 201 RideRequestResponse |
| GET `/api/ride-requests` | Все; fromLocalityKey, toLocalityKey, date, page, size | Страница RideRequestResponse |
| GET `/api/ride-requests/{id}` | Все | RideRequestResponse |
| GET `/api/my/ride-requests` | Автор; page, size | Страница своих RideRequestResponse |
| POST `/api/ride-requests/{id}/cancel` | Автор или выбранный водитель | RideRequestResponse |
| POST `/api/ride-requests/{id}/complete` | Выбранный водитель | RideRequestResponse |
| GET `/api/ride-requests/{rideRequestId}/contacts` | Автор и выбранный водитель | TransportContactsResponse |

| Поле RideRequestCreateRequest | Правило |
| --- | --- |
| `from`, `to` | Обязательные LocationRequest |
| `departureAt` | Будущее время со смещением +06:00 |
| `passengers` | Целое от 1 до 8 |
| `baggage` | Обязательное boolean |
| `desiredPrice` | Необязательная цена за пассажира; null означает, что цена не указана |
| `comment` | Необязательно; до 1000 символов |
| `contactMethod` | CALL, WHATSAPP или TELEGRAM |

`RideRequestResponse`: `id`, `passenger` (id/name), `from`, `to`, `departureAt`, `passengers`, `baggage`, `desiredPrice`, `comment`, `contactMethod`, `status`, `active`, `createdAt`, `updatedAt`. Способ связи показывается без номера; контакты загружаются отдельно.

Поиск возвращает OPEN с будущим временем. Фильтры необязательны; `date` означает сутки Бишкека. Сортировка: departureAt ASC, id ASC. «Мои» возвращает все записи автора, createdAt DESC, id DESC; параметра `scope` у публикаций нет.

### Предложения водителей

| Метод и адрес | Доступ и запрос | Ответ |
| --- | --- | --- |
| POST `/api/ride-requests/{rideRequestId}/offers` | Водитель с телефоном и автомобилем; RideOfferCreateRequest | 201 RideOfferResponse |
| GET `/api/ride-requests/{rideRequestId}/offers` | Автор заявки; page, size | Страница RideOfferResponse |
| GET `/api/my/ride-offers` | Водитель; scope, page, size | Страница своих RideOfferResponse |
| GET `/api/ride-offers/{id}` | Участники | RideOfferResponse |
| POST `/api/ride-offers/{id}/accept` | Автор заявки | RideOfferResponse |
| POST `/api/ride-offers/{id}/withdraw` | Водитель предложения | RideOfferResponse |

`RideOfferCreateRequest`: обязательная `price`, необязательный `comment` до 1000 символов. `RideOfferResponse`: `id`, `rideRequestId`, `driver`, `vehicle` (PublicVehicleResponse), `price`, `comment`, `status`, `createdAt`, `updatedAt`.

Статусы заявки: OPEN, DRIVER_SELECTED, COMPLETED, CANCELLED. Предложение проходит PENDING → ACCEPTED/NOT_SELECTED/WITHDRAWN; принятое предложение становится CANCELLED при отмене перевозки. При выборе одного водителя остальные ожидающие предложения становятся NOT_SELECTED.

Создание и принятие доступны до отправления по открытой заявке. У одного водителя может быть одно PENDING или ACCEPTED предложение; на собственную заявку откликнуться нельзя. `active` у публикации означает OPEN с будущим временем.

Отменить согласованную перевозку может автор или выбранный водитель, завершить только водитель. Завершённую отменить нельзя. Повтор отмены и завершения не меняет запись. Просроченная OPEN остаётся в истории, отмена возвращает `publication_closed`.

Контакты выдаются при DRIVER_SELECTED или COMPLETED. Чужой участник при наличии выбранного предложения получает 403; отсутствие принятого предложения возвращает `contacts_unavailable`.

В `scope=active` своих предложений попадают PENDING/ACCEPTED по OPEN/DRIVER_SELECTED с будущим временем отправления. После этого времени предложение попадает в history, даже если перевозка ещё не завершена. Без `scope` возвращаются все свои предложения.

Основные ошибки: 403 `self_request` или `forbidden`; 409 `phone_required`, `vehicle_required`, `duplicate_offer`, `publication_closed`, `driver_already_selected`, `invalid_state`, `contacts_unavailable`. Чужое предложение по ID возвращает 404.

## 15. Дополнительные поля поездки и грузовой заявки

| Поле | Правило |
| --- | --- |
| `TripCreateRequest.allowsPickupAtAddress` | Можно забрать пассажира по адресу; по умолчанию false |
| `TripCreateRequest.pickupArea` | Необязательное уточнение до 200 символов; сохраняется только при allowsPickupAtAddress=true |
| `TripCreateRequest.allowsSmallCargo` | Небольшой груз оформляется как посылка; требует allowsParcels=true, по умолчанию false |
| `CargoRequestCreateRequest.loaders` | Целое 0-3; 0 означает, что грузчики не нужны, 3 означает «3 и больше». null или отсутствие поля даёт 0 |

Эти поля возвращаются в TripResponse и CargoRequestResponse. `smallCargo=true` в GET `/api/trips?mode=parcel` выбирает поездки с allowsSmallCargo=true. Без фильтра возвращаются все поездки, принимающие посылки. Передача `smallCargo` в пассажирском режиме или значения, отличного от true, возвращает 400 `invalid_request`.

Ошибки полей: `allowsSmallCargo: requires_parcels`, `pickupArea: invalid_length`, `loaders: out_of_range` в ответе 400 `validation_failed`.

## 16. Заказы на обратный путь

Компонент `frontend/src/publications/RelatedOrders.tsx` показывает заказы водителю завершённой поездки или выбранному водителю завершённой грузовой перевозки. Отдельного API нет.

Он запрашивает первую страницу, до 50 записей каждого типа: `/api/ride-requests`, `/api/parcel-orders` и `/api/cargo-requests`. Начало маршрута совпадает с пунктом назначения завершённой перевозки. Грузовые заявки запрашиваются только для PORTER/GAZELLE/TRUCK с соответствующим `vehicleType`.

Из полученных записей выбираются чужие заказы на сегодня, завтра и послезавтра по Бишкеку. Сначала идут направления обратно в пункт отправления, затем остальные; внутри групп ближайшие по времени. Карточка открывает подробности заказа. При ошибке доступен повтор запроса.

## 17. «Мой транспорт свободен»

`FreeTransport` описывает доступность автомобиля по маршруту или району. Форма: `/create.html?type=free-transport`. Поиск: `/?view=search&mode=freeTransport`. Данные автомобиля берутся из аккаунта.

### Объявления

| Метод и адрес | Доступ и запрос | Ответ |
| --- | --- | --- |
| POST `/api/free-transports` | Водитель с автомобилем и телефоном; FreeTransportCreateRequest | 201 FreeTransportResponse |
| GET `/api/free-transports` | Все; фильтры ниже | Страница FreeTransportResponse |
| GET `/api/free-transports/{id}` | Все, в том числе после снятия или истечения срока | FreeTransportResponse |
| GET `/api/my/free-transports` | Автор; scope, page, size | Страница своих FreeTransportResponse |
| POST `/api/free-transports/{id}/withdraw` | Автор | FreeTransportResponse |
| GET `/api/users/{id}/free-transports` | Все; page, size | Страница действующих объявлений водителя |

| Поле FreeTransportCreateRequest | Правило |
| --- | --- |
| `mode` | ROUTE или AREA |
| `from`, `to` | Обязательные LocationRequest для ROUTE, иначе null |
| `area` | Обязательный LocationRequest для AREA, иначе null |
| `availableFrom` | ISO 8601, +06:00; может быть в прошлом для уже начавшейся доступности |
| `availableUntil` | ISO 8601, +06:00; позже availableFrom и текущего времени |
| `conditions` | Необязательно; до 1000 символов |
| `priceUnit` | PER_TRIP, PER_HOUR или NEGOTIABLE |
| `price` | Обязательные деньги для PER_TRIP/PER_HOUR, null для NEGOTIABLE |

Период включает начало, но не конец. Одна публикация содержит один маршрут или район; смешение полей отклоняется. Вместимость и грузоподъёмность берутся из автомобиля, отдельное число свободных мест не задаётся.

`FreeTransportResponse`: `id`, `driver`, `vehicle` (PublicVehicleResponse), `mode`, `from`, `to`, `area`, `availableFrom`, `availableUntil`, `conditions`, `priceUnit`, `price`, `status`, `active`, `createdAt`, `updatedAt`. Неиспользуемые точки и договорная цена возвращаются как null.

### Поиск и состояние

Фильтры: `mode`, `fromLocalityKey`, `toLocalityKey`, `areaLocalityKey`, `date`, `vehicleType`, `page`, `size`. Все необязательны и применяются совместно. Ключ района нельзя смешивать с ключами маршрута; несовместимые фильтры дают 400 `invalid_request`. Длина непустого ключа ограничена 100 символами.

Поиск возвращает OPEN с availableUntil позже текущего времени, сортировка availableFrom ASC, id ASC. `date` означает пересечение периода с сутками Бишкека; прошедшая дата возвращает пустой список. `active=true` включает будущую доступность и не означает, что машина свободна прямо сейчас.

Статусы объявления: OPEN, BOOKED, WITHDRAWN, COMPLETED. Просроченная OPEN сохраняет статус, но имеет active=false. «Мои»: scope=active возвращает active=true; scope=history возвращает занятые, завершённые, снятые и просроченные. Принятый заказ остаётся в активных запросах. Без scope выдаются все публикации автора, createdAt DESC, id DESC.

Автор снимает OPEN или BOOKED. Просроченную OPEN снять нельзя; повторное снятие WITHDRAWN не меняет запись. Снятие закрывает ожидающие запросы, но сохраняет принятый заказ. Автомобиль нельзя изменить при открытом непросроченном объявлении или принятом незавершённом запросе, в том числе после снятия объявления.

### Запросы клиентов

`FreeTransportRequestCreateRequest`: `date` (YYYY-MM-DD), непустое `description` до 1000 символов и необязательный `comment` до 1000 символов. Дата должна пересекаться с доступностью автомобиля и не быть в прошлом. Нужен телефон; запрос на свою, снятую, занятую или просроченную публикацию запрещён.

| Метод и адрес | Доступ и действие | Ответ |
| --- | --- | --- |
| POST `/api/free-transports/{id}/requests` | Клиент; создать запрос | 201 FreeTransportRequestResponse |
| GET `/api/free-transports/{id}/requests` | Водитель; page, size | Страница FreeTransportRequestResponse |
| GET `/api/my/free-transport-requests` | Участник; scope, freeTransportId, page, size | Страница своих входящих и исходящих запросов |
| POST `/api/free-transport-requests/{id}/accept` | Водитель; принять | FreeTransportRequestResponse |
| POST `/api/free-transport-requests/{id}/reject` | Водитель; отклонить ожидающий запрос | FreeTransportRequestResponse |
| POST `/api/free-transport-requests/{id}/cancel` | Любая сторона; отменить ожидающий или принятый запрос | FreeTransportRequestResponse |
| POST `/api/free-transport-requests/{id}/complete` | Водитель; завершить принятый заказ | FreeTransportRequestResponse |
| GET `/api/free-transport-requests/{id}/contacts` | Участники принятого или завершённого заказа | TransportContactsResponse |

`FreeTransportRequestResponse`: `id`, `freeTransportId`, `client` (id/name), `date`, `description`, `comment`, `status`, `createdAt`, `updatedAt`. Списки сортируются по createdAt DESC, id DESC. Отдельного GET для запроса по ID нет; контакты загружаются своим адресом.

Статусы запроса: PENDING, ACCEPTED, REJECTED, CANCELLED, COMPLETED, CLOSED. У клиента может быть один ожидающий или принятый запрос на публикацию. Принятие одного переводит публикацию в BOOKED и закрывает остальные ожидающие запросы. Завершение переводит публикацию в COMPLETED, отмена принятого заказа в WITHDRAWN. Автоматического возврата в поиск нет.

Истечение периода объявления или даты запроса закрывает оставшийся PENDING. Принятый заказ можно завершить или отменить позже. В активных запросах находятся действующие PENDING и ACCEPTED, остальные в истории. Повтор того же конечного действия не меняет запись; несовместимое действие даёт 409 `invalid_state`.

Контакты доступны только участникам ACCEPTED или COMPLETED. Цена и единица берутся из объявления; договорную цену стороны обсуждают после принятия.

## 18. Подходящие заказы для поездки водителя

GET `/api/trips/{id}/matches` доступен водителю этой поездки. Чужая поездка возвращает 403, отсутствующая 404, закрытая или с прошедшим временем 409 `publication_closed`.

`TripMatchesResponse`: `tripId`, `dateFrom`, `dateTo`, `availableSeats`, `rideRequests`, `parcelOrders`, `cargoRequests`.

Подбор использует совпадение ключей начала и конца маршрута. Окно дат включает день перед отправлением, день отправления и следующий день по Бишкеку. Попадают только чужие открытые действующие заказы, до 20 каждого типа, ближайшие сначала.

- Пассажирская заявка: число пассажиров не больше свободных мест поездки.
- Самостоятельная посылка: поездка принимает посылки.
- Груз: тип автомобиля совпадает с требуемым.

Если условие не выполнено, соответствующий список пуст. Подбор только читает данные; отклик отправляется из подробностей заказа. Поиск по близости, GPS и автоматическое принятие не выполняются.
