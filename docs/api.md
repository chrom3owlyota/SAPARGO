# API SAPARGO

[Функции прототипа](prototype.md) · [Структура кода](structure.md)

[Swagger UI и живая схема OpenAPI](swagger.md) · [Запуск и примеры запросов для QA](../qa/api-contracts.md).

## 1. Общие правила

- Базовый путь `/api`. Тела обычно в JSON. Вход принимает форму `application/x-www-form-urlencoded`. Для загрузки фотографий и жалоб с вложениями используется `multipart/form-data`. Содержимое фотографии возвращается как изображение.
- Внутренние `id` заказов, предложений, пользователей и финансовых операций - UUID. У публикаций и самостоятельных заявок также есть постоянный `publicId` для отображения и поиска (раздел 32); в адресах API сохраняется UUID. У сообщения чата числовой `id`, а `clientMessageId` задаёт отправитель. Для отсутствующего объекта обычно возвращается 404.
- Автор, водитель, владелец автомобиля определяются по сессии. Клиент не передаёт их ID в создающих запросах. Право на конкретный объект проверяется сервисом, а не только SecurityConfig.
- Неизвестные/недопустимые значения и неправильный JSON - 400. Конфликт с текущим состоянием - 409. Нет входа - 401. Нет права - 403. Для приватной записи постороннему возвращается 404 без её данных.
- Коды успеха зависят от операции. Создание обычно возвращает 201, чтение и изменение — 200. Фото и запись избранного можно удалить с ответом 204 без тела. У повторов финансовых операций и отправки сообщений собственные правила (разделы 29 и 31).
- Страницы `PageResponse` содержат `items`, `page`, `size`, `totalElements`. Обычно `page=0`, `size=20`, допустимы размеры 1–50. Избранное, фотографии и настройки комиссий возвращают массивы. Для истории чата используются курсоры `before` или `after`.
- Цены в ответах перевозок — строки десятичного числа, например `"700.00"`; на сервере `BigDecimal`, в БД `numeric(12,2)`. Валюта KGS. Диапазон 0.00-9999999999.99, не более двух знаков; бесплатная перевозка допустима. Бюджет 0 означает указанный нулевой бюджет, а не отсутствие значения. Цена не округляется молча.
- Вес и грузоподъёмность - десятичные строки в кг, `numeric(12,3)`, больше 0, максимум 999999999.999. Координаты - JSON-числа, конечные: широта −90..90, долгота −180..180.
- `departureAt` - ISO 8601 с UTC+6: `2026-10-08T11:00:00+06:00`, в Java `OffsetDateTime`, в БД `timestamptz`. Принимать только смещение +06:00 и время в будущем при создании. Сервер выдаёт даты в зоне `Asia/Bishkek`. Фильтр `date=2026-10-08` означает сутки Бишкека. `createdAt`, `updatedAt` - такой же формат; задаёт сервер.
- Строки, кроме пароля, обрезаются по краям. Обязательные строки не могут состоять из пробелов. Пользовательский текст выводится через `textContent`, без исполнения HTML.
- Клиент блокирует повторное нажатие во время отправки. Сервер отдельно защищает уникальность действующих заявок и повторные переходы статусов. Изменяющий запрос после сетевой ошибки автоматически не повторяется.

## 2. Сессия, CSRF, язык

Авторизация сессионная; браузер отправляет cookie своего сервера. JWT и хранение токенов в localStorage не используются. Перед первым POST, PUT, PATCH или DELETE получить `GET /api/csrf`, затем передавать полученный `token` в заголовке с именем `headerName`. CSRF нужен также для входа, регистрации и выхода.

После успешного входа, регистрации с автоматическим входом или выхода получить новый токен перед следующей записью. Клиент `frontend/src/api.ts` делает это сам. При `csrf_invalid` он сбрасывает кеш, но не повторяет действие за пользователя. Истёкшая сессия требует нового входа; введённые несекретные поля формы сохраняются.

Пользователей из БД загружает `DatabaseUserDetailsService`. Регистрация создаёт аккаунт и автомобиль в одной транзакции, открывает сессию и обновляет её идентификатор.

Пароль: 8-64 символа и не более 72 байт UTF-8 для BCrypt; без пробелов и других пробельных символов. `passwordConfirmation` должен совпадать. В ответах никогда нет пароля или его хеша. Email нормализуется в нижний регистр и уникален. При входе фронт отправляет нормализованный email; серверный поиск также не зависит от регистра.

`GET /api/auth/rules` доступен без входа и возвращает действующие ограничения для интерфейса: `{"nameMinLength":1,"nameMaxLength":100,"passwordMinLength":8,"passwordMaxLength":64,"passwordMaxUtf8Bytes":72}`. Регистрация, смена и восстановление используют одну серверную проверку нового пароля; интерфейс получает её пределы через этот API. Новая политика не применяется к текущему паролю при его проверке. Новый пароль с любым пробельным символом недопустим: `fieldErrors.password = password_whitespace`. Длина считается одинаково в Java и JavaScript (единицы UTF-16), предел байт — по UTF-8. Проверка длины не является защитой от перебора; требования к регистру, цифрам и специальным символам текущей политикой не заданы.

Язык - `ru`/`ky`/`en` (код кыргызского - `ky`, не `kg`). Эти значения принимают регистрация, смена языка аккаунта и параметр `language` поиска мест. Для гостя по умолчанию `ru`, выбор сохраняется в браузере. При регистрации сохраняется текущий выбор; после входа `/api/account` возвращает язык аккаунта. `PATCH /api/account/language` сохраняет смену для следующих входов. По стабильным кодам ошибок фронт выбирает текст RU/KY/EN; письмо восстановления пароля отправляется на языке аккаунта; текст пользователя автоматически не переводится.

## 3. Входные DTO

Все перечисленные поля обязательны, если явно не указано «необязательно». Поля ответа, ID владельцев и статусы в запросах не принимаются как источник прав или состояния.

| DTO | Поля и ограничения |
| --- | --- |
| `LocationRequest` | `label`: 1-255; `latitude`, `longitude`: координаты; `localityKey`: 1-100, стабильный ключ населённого пункта; `localityName`: 1-100, название для отображения. Поля берутся из выбранного результата карты, а не только из набранного текста |
| `VehicleRequest` | `type`: активный код из справочника `VEHICLE_TYPE` (иначе `type: invalid`); `brand`, `model`: 1-100; `color`: обязательный код цвета WHITE/BLACK/GRAY/SILVER/RED/BLUE/LIGHT_BLUE/GREEN/BEIGE/BROWN/YELLOW/ORANGE/PURPLE/BURGUNDY/GOLD, другое значение — 400 `validation_failed` с `fieldErrors.color = invalid_color` (`vehicle.color` при регистрации); `licensePlate`: госномер КР в одном из форматов `01 123 ABC`, `01 123 AB` (юрлица) или `B 1234 AB` (старый образец); регистр, пробелы, `-`, `.` и похожие кириллические буквы допускаются и приводятся к виду `01123ABC`; код региона проверяется по GET `/api/license-plates/rules`; номер уникален среди всех автомобилей; `passengerCapacity`: целое 0-60 без водителя; `loadCapacityKg`, `bodyType`: обязательны для грузового типа (применимость только CARGO), иначе null. Кузов OPEN/CLOSED/TENT/REFRIGERATED/OTHER; `supportsAnimalTransport`: boolean, по умолчанию false; владелец вручную подтверждает пригодность автомобиля для животных |
| `RegisterRequest` | `name`: 1-100; `email`: корректный адрес ≤254; `password`, `passwordConfirmation`: правило выше; `language`: ru/ky/en; `phone`: необязательно для клиента, обязательно при автомобиле; `phoneCountry`: ISO страны, правила — [phone-numbers.md](phone-numbers.md); `vehicle`: VehicleRequest или null. Клиент получает CLIENT, при автомобиле добавляется DRIVER |
| `PhoneUpdateRequest` | `phone`: национальная часть или полный международный номер; `phoneCountry`: ISO из GET `/api/phone-countries`; запись в E.164, проверка длины и диапазона страны; совместимость старых запросов описана в [phone-numbers.md](phone-numbers.md) |
| `LanguageUpdateRequest` | `language`: ru/ky/en |
| `NameUpdateRequest` | `name`: 1-100, как при регистрации |
| `TripCreateRequest` | `from`, `to`: LocationRequest; `departureAt`; `offeredSeats`: целое 0..passengerCapacity автомобиля, для грузового автомобиля (PORTER, GAZELLE, TRUCK) только 0 или 1, дробное количество мест отклоняется; `pricePerPassenger`: деньги, обязательно при offeredSeats > 0, иначе null; `allowsParcels`, `allowsBaggage`, `allowsAnimals`: boolean; `allowsAnimals` необязательно и по умолчанию false; `comment`: необязательно ≤1000. Есть хотя бы место или allowsParcels=true. Ошибки мест возвращаются в `fieldErrors.offeredSeats`: `out_of_range`, `cargo_one_passenger`, `passenger_capacity`, `trip_needs_capability`, для дробного числа `invalid_precision` |
| `CargoRequestCreateRequest` | `from`, `to`, `departureAt`; `vehicleType`: активный тип транспорта с применимостью CARGO; `serviceCategory`: необязательно, активная категория услуги с применимостью CARGO; `cargoType`: 1-200; `weightKg`; `lengthM`, `widthM`, `heightM`: габариты в метрах, от 0,01 до 30, до двух знаков после запятой, указываются все три; `dimensions`: до 1000 символов, только для старых клиентов без отдельных габаритов; `budget`: деньги; `comment`: необязательно ≤1000 |
| `AnimalRequestCreateRequest` | `from`, `to`, `departureAt`; `animalType`: HORSES/COWS/SHEEP/GOATS/OTHER; `animalCount`: целое 1–10 000; `vehicleType`: активный тип транспорта с применимостью CARGO, иначе `fieldErrors.vehicleType=invalid`; `serviceCategory`: необязательно, активная категория с применимостью ANIMALS; `budget`: деньги; `comment`: необязательно ≤1000; `recipient`: AnimalRecipientRequest, необязателен для совместимости (по умолчанию SENDER), см. [animal-recipient.md](animal-recipient.md). Вес, габариты, грузчики и `cargoType` не передаются |
| `SeatsUpdateRequest` | `offeredSeats`: целое 0..вместимость авто, для грузового автомобиля не больше 1, не ниже числа подтверждённых пассажиров; вместимость и тип берутся на момент публикации. Для старых грузовых поездок ранее указанные места и подтверждённые пассажиры сохраняются, новое значение ограничено одним местом. Коды ошибок те же, что при создании поездки; если offeredSeats > 0, в поездке уже должна быть цена за место |
| `ParcelCreateRequest` | `description`: 1-1000; подсказка формы просит указать тип, вес и размеры |
| `PriceRequest` | `price`: деньги, общая стоимость перевозки |
| `CargoOfferCreateRequest` | `price`: деньги; `comment`: необязательно ≤1000; автомобиль определяется по владельцу |

Для операций без полей тело не нужно. Одно пассажирское участие всегда равно одному месту, поле `seats` в запросе не используется. Телефон обязателен до создания публикации, любой заявки или предложения. Нет телефона - 409 `phone_required`; нет автомобиля для действия водителя - 409 `vehicle_required`.

## 4. Ответы

`LocationResponse` повторяет поля LocationRequest. `VehicleResponse` содержит `id` и все поля VehicleRequest; полный ответ доступен владельцу. `PublicVehicleResponse` содержит `id`, `type`, `brand`, `model`, `color`, `passengerCapacity`, `loadCapacityKg`, `bodyType`, `supportsAnimalTransport`, без госномера. `UserSummaryResponse`: только `id`, `name`. `color` в ответах — код цвета; у автомобилей, добавленных до появления списка, может остаться прежний текст, если миграция 041 не распознала его.

| DTO | Поля |
| --- | --- |
| `AccountResponse` | `id`, `name`, `email`, `phone` (null допустим), `roles` (массив CLIENT/DRIVER/ADMIN), `language`, `vehicle` (VehicleResponse или null), `restriction` (действующее ограничение аккаунта или null, раздел 23), `vehicleRestriction` (`reason`, `restrictedAt` - действующее ограничение своего автомобиля или null) |
| `TripResponse` | `id`, `driver` (UserSummaryResponse), `vehicle` (PublicVehicleResponse), `from`, `to`, `departureAt`, `offeredSeats`, `availableSeats`, `pricePerPassenger`, `allowsParcels`, `allowsBaggage`, `allowsAnimals`, `comment`, `status`, `acceptingRequests` (boolean), `createdAt`, `updatedAt` |
| `CargoRequestResponse` | `id`, `client` (UserSummaryResponse), `from`, `to`, `departureAt`, `vehicleType`, `cargoType`, `weightKg`, `dimensions`, `budget`, `comment`, `status`, `acceptingOffers` (boolean), `createdAt`, `updatedAt`, `requestType` (CARGO/ANIMALS), `animalType`, `animalCount`, `serviceCategory` (код или null). Для ANIMALS поля `cargoType`, `weightKg`, `dimensions` равны null |
| `PassengerRequestResponse` | `id`, `tripId`, `passenger` (UserSummaryResponse), `status`, `agreedPrice` (null до подтверждения), `createdAt`, `updatedAt` |
| `ParcelRequestResponse` | `id`, `tripId`, `sender` (UserSummaryResponse), `description`, `price` (null до цены), `status`, `createdAt`, `updatedAt` |
| `CargoOfferResponse` | `id`, `cargoRequestId`, `driver` (UserSummaryResponse), `vehicle` (PublicVehicleResponse), `price`, `comment`, `status`, `createdAt`, `updatedAt` |
| `TransportContactsResponse` | `client`: объект id/name/phone; `driver`: объект id/name/phone; `licensePlate`: строка; для выбранной перевозки ANIMALS добавлен закрытый `recipient`: AnimalRecipientResponse; в остальных сценариях поле отсутствует |
| `PublicUserResponse` | `id`, `name`, `registeredAt`, `vehicle` (`{"id","type","brand"}` или null), `completedTransports` (целое ≥ 0), `rating` (число или null), `reviewsCount` (целое ≥ 0). Подробности в разделе 12 |

Поиск возвращает страницу TripResponse или CargoRequestResponse. «Мои» возвращает те же DTO, включая закрытые записи. Списки заявок возвращают страницу соответствующего Response. Общая выдача карточек находится в `/api/my/activity` (раздел 12). Публичные подробности не включают телефоны, email, списки пассажиров или предложения других водителей. Приватные списки загружаются отдельными запросами.

Контакты доступны только двум сторонам подтверждённой или завершённой перевозки. В отменённых, отклонённых и ожидающих записях контакты через API не выдаются; отмена не может удалить уже увиденное человеком. Для груза контакт привязан к принятому предложению и состоянию родительской заявки. Пока перевозка действует, автомобиль водителя изменить нельзя (раздел 12). После завершения или отмены записи показывают текущие данные автомобиля: отдельная копия данных для истории в прототипе не хранится.

Пример TripResponse (для примеров ниже `trip` означает полный объект этой формы):

```json
{"id":"7b7f3d4a-7b0e-4c2a-9f5d-1e8a6b3c4d21","driver":{"id":"2c4e8a91-5b6d-4f20-a7c3-91d2e5f6a8b4","name":"Водитель"},"vehicle":{"id":"9a1c5e72-3d84-4b6f-8e20-c7a9d1f4b563","type":"CAR","brand":"Toyota","model":"Camry","color":"WHITE","passengerCapacity":4,"loadCapacityKg":null,"bodyType":null},"from":{"label":"Бишкек","latitude":42.8746,"longitude":74.5698,"localityKey":"example:b:g","localityName":"Бишкек"},"to":{"label":"Нарын","latitude":41.4287,"longitude":75.9911,"localityKey":"example:n:g","localityName":"Нарын"},"departureAt":"2026-10-08T11:00:00+06:00","offeredSeats":3,"availableSeats":3,"pricePerPassenger":"700.00","allowsParcels":true,"allowsBaggage":true,"allowsAnimals":false,"comment":null,"status":"PUBLISHED","acceptingRequests":true,"createdAt":"2026-10-04T12:00:00+06:00","updatedAt":"2026-10-04T12:00:00+06:00"}
```

Ключи `example:*` только для примера JSON; не создаются из названий городов. Правила формирования ключей описаны в [maps.md](maps.md).

## 5. Операции аккаунта

Все изменяющие операции требуют CSRF. В столбце «Ответ» указаны HTTP-код и точная схема из раздела 4 либо полный короткий пример. Общие ошибки из раздела 9 применимы ко всем адресам.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/csrf` | Все; без полей | 200 `{"headerName":"X-CSRF-TOKEN","token":"..."}` | - |
| POST `/api/auth/register` | Гость; RegisterRequest | 201 AccountResponse, сразу авторизован | 409 email_taken; 400 validation_failed/password_mismatch |
| POST `/api/auth/login` | Гость; поля формы email/password | 204 | 401 invalid_credentials; 403 account_blocked/csrf_invalid |
| POST `/api/auth/logout` | Текущая сессия, без полей | 204 | 403 csrf_invalid |
| GET `/api/account` | Вошедший; без полей | 200 AccountResponse | 401 authentication_required |
| GET `/api/phone-countries` | Публично; без тела | 200 массив стран и правил: id, nameRu, nameKy, callingCode, nationalPattern, nationalLengths, example | — |
| GET `/api/license-plates/rules` | Публично; без тела | 200 `regions` (коды для `01 123 ABC` и `01 123 AB`) и `legacyRegions` (буквы старого образца `B 1234 AB`). Список задаётся в `sapargo.license-plates` | — |
| PATCH `/api/account/phone` | Вошедший; PhoneUpdateRequest | 200 AccountResponse | 400 validation_failed |
| PATCH `/api/account/language` | Вошедший; LanguageUpdateRequest | 200 AccountResponse | 400 validation_failed |
| GET `/api/account/vehicle` | Вошедший; без полей | 200 VehicleResponse | 404 not_found, если авто нет |
| POST `/api/account/vehicle` | Вошедший клиент с телефоном; VehicleRequest | 201 VehicleResponse; добавляется DRIVER | 409 vehicle_already_exists/phone_required/license_plate_taken; 400 validation_failed (`licensePlate`: required, license_plate_format, license_plate_region) |
| PATCH `/api/account/name` | Вошедший; NameUpdateRequest | 200 AccountResponse | 400 validation_failed |
| GET `/api/auth/rules` | Все; без полей | 200 AccountRulesResponse, ограничения имени и нового пароля | — |
| POST `/api/account/password` | Вошедший; PasswordChangeRequest, текущий и новый пароли | 204; текущая сессия сохранена, остальные сессии и старые ссылки завершены | 400 validation_failed/password_mismatch |
| POST `/api/account/password-reset` | Вошедший; тело не требуется | 204; запрос ссылки на email текущего аккаунта | 429 too_many_requests |
| PUT `/api/account/vehicle` | Вошедший владелец автомобиля; VehicleRequest | 200 VehicleResponse | 409 vehicle_required/vehicle_in_use/license_plate_taken; 400 validation_failed. Неизменённый ранее сохранённый номер повторно не проверяется по формату |
| GET `/api/users/{id}` | Все; ID пользователя | 200 PublicUserResponse | 404 not_found |

Адрес email аккаунта изменить нельзя. Пароль меняется с проверкой текущего пароля либо сбрасывается через одноразовую ссылку (раздел 19). Телефон для подтверждённой перевозки берётся из текущего аккаунта; смена телефона обновляет контакт, но не маршрут или цену. Правила изменения автомобиля и публичного профиля - в разделе 12.

Имя в регистрации и `PATCH /api/account/name`: 1–100 символов после обрезки пробелов по краям; пустое — `fieldErrors.name = required`, слишком длинное — `invalid_length`. Телефон проверяется общими правилами [phone-numbers.md](phone-numbers.md), включая страну и совпадение международного кода.

`PasswordChangeRequest`: `{"currentPassword":"old-password","password":"new-password","passwordConfirmation":"new-password"}`. Все поля обязательны. Неверный текущий пароль: `400 validation_failed`, `fieldErrors.currentPassword = incorrect_password`. Ошибки нового пароля: `fieldErrors.password = required|invalid_length|password_whitespace|password_unchanged`; подтверждения: `fieldErrors.passwordConfirmation = required|password_mismatch`. Новый пароль должен отличаться от текущего (`password_unchanged`). Ошибка не меняет пароль, версию сессий и действующие ссылки восстановления. Смена выполняется с блокировкой строки пользователя, общей с восстановлением пароля; после `204` текущая сессия остаётся авторизованной с новым идентификатором и версией, CSRF продолжает работать. Другие сессии теряют доступ при следующем запросе. Версия текущей сессии берётся из выполненной операции, а не из повторного чтения пользователя. Нового пользователя или email в запросе нет — меняется только текущий аккаунт.

`POST /api/account/password-reset` всегда использует email из текущего аккаунта на сервере. Переданное клиентом поле `email` не меняет получателя. Действуют те же срок ссылки, обработка SMTP-ошибок и ограничение частоты, что и для публичного восстановления. Оба адреса `/api/account/password*` требуют авторизации и CSRF.

Пример регистрации: `{"name":"Клиент","email":"client@example.com","password":"example123","passwordConfirmation":"example123","language":"ru","phone":null,"vehicle":null}`. Успех: `{"id":"4e7a2c91-6b53-4d80-a1f9-3c5e7b2d9046","name":"Клиент","email":"client@example.com","phone":null,"roles":["CLIENT"],"language":"ru","vehicle":null}`. Эти данные только пример, а не создаваемый аккаунт.

## 6. Публикации и поиск

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/trips` | Все; фильтры ниже | 200 страница TripResponse | 400 invalid_request |
| GET `/api/trips/{id}` | Все; ID поездки | 200 TripResponse | 404 not_found |
| POST `/api/trips` | Водитель с телефоном; TripCreateRequest | 201 TripResponse | 409 vehicle_required/phone_required; 400 validation_failed |
| GET `/api/my/trips` | Вошедший; scope/page/size | 200 страница своих TripResponse | 401 authentication_required; 400 invalid_request |
| PATCH `/api/trips/{id}/seats` | Только водитель этой поездки; SeatsUpdateRequest | 200 TripResponse с новыми offeredSeats/availableSeats | 409 seats_below_confirmed/publication_closed/price_required |
| POST `/api/trips/{id}/cancel` | Только водитель; без тела | 200 TripResponse, status=CANCELLED | 409 invalid_state |
| POST `/api/trips/{id}/complete` | Только водитель; без тела; не раньше `departureAt` | 200 TripResponse, status=COMPLETED | 409 invalid_state/departure_not_reached |
| GET `/api/cargo-requests` | Все; фильтры ниже | 200 страница CargoRequestResponse | 400 invalid_request |
| GET `/api/cargo-requests/{id}` | Все; ID заявки | 200 CargoRequestResponse | 404 not_found |
| GET `/api/directions/popular` | Все; role=client или driver, по умолчанию client | 200 PopularDirectionsResponse, до 8 направлений | 400 invalid_request |
| POST `/api/cargo-requests` | Клиент с телефоном; CargoRequestCreateRequest | 201 CargoRequestResponse | 409 phone_required; 400 validation_failed |
| GET `/api/my/cargo-requests` | Вошедший; scope/page/size | 200 страница своих CargoRequestResponse | 401 authentication_required; 400 invalid_request |
| POST `/api/cargo-requests/{id}/cancel` | Автор либо выбранный водитель; без тела | 200 CargoRequestResponse, status=CANCELLED | 409 invalid_state |
| POST `/api/cargo-requests/{id}/complete` | Только выбранный водитель; без тела; не раньше `departureAt` | 200 CargoRequestResponse, status=COMPLETED | 409 invalid_state/departure_not_reached |

Фильтры поездок: `mode=passenger|parcel` (по умолчанию `passenger`), `fromLocalityKey`, `toLocalityKey`, `date`, `minSeats`, `maxPrice`, `vehicleType`, `allowsAnimals`, `page`, `size`. Фильтры грузовых заявок: `fromLocalityKey`, `toLocalityKey`, `date`, `vehicleType`, `serviceCategory`, `sort`, `page`, `size`. `sort` (так же для `GET /api/animal-requests`): `DEPARTURE` (по умолчанию: сначала продвигаемые, затем ближайшая перевозка), `PUBLISHED` (сначала новые), `PRICE_ASC`, `PRICE_DESC` (по бюджету). При равных значениях порядок задаёт время перевозки и `id`, поэтому страницы не пересекаются. Неизвестное значение - 400 invalid_request. Фильтры необязательны для начальной ленты, заданные применяются совместно. Форма поиска просит обе точки и дату. Ключи населённых пунктов кодируются через `URLSearchParams`. Груз ищется по населённым пунктам, а не точным адресам; тип транспорта совпадает с фильтром.

Параметры `GET /api/trips`:

| Параметр | Допустимые значения | Применение |
| --- | --- | --- |
| `minSeats` | Целое число от `1` и выше | Только `mode=passenger`; выбирает поездки, где свободных мест не меньше значения. Свободные места вычисляются как `offeredSeats` минус подтверждённые заявки пассажиров. |
| `maxPrice` | Неотрицательное десятичное число, максимум 2 знака после точки, например `600`, `600.5`, `600.00` | Только `mode=passenger`; цена за одного пассажира должна быть не выше значения. |
| `vehicleType` | Код из справочника `VEHICLE_TYPE` | `mode=passenger` и `mode=parcel`; фильтрует по типу автомобиля поездки. |
| `allowsAnimals` | `true` или `false` | Только `mode=passenger`; `true` - только поездки, в которых водитель разрешил перевозку животных, `false` - только поездки с запретом. Без параметра показываются оба варианта. |

Параметры `minSeats`, `maxPrice` и `allowsAnimals` не поддерживаются в режиме `parcel`; передача этих параметров в режиме `parcel` возвращает `400 invalid_request`. Для `vehicleType` регистр имеет значение. Неверный формат или значение вне допустимого диапазона возвращает `400 invalid_request`; для `vehicleType` и `serviceCategory` проверяется формат кода, а код, которого нет в справочнике, даёт пустую выдачу. Отсутствующий параметр не ограничивает выдачу. Быстрые даты «Сегодня» и «Завтра» в форме вычисляются по часовому поясу `Asia/Bishkek` (UTC+06:00), а выбор даты вручную остаётся доступен.

Пример запроса с несколькими фильтрами: `GET /api/trips?mode=passenger&fromLocalityKey=example%3Ab%3Ag&toLocalityKey=example%3An%3Ag&date=2026-10-15&minSeats=4&maxPrice=600&vehicleType=MINIVAN&allowsAnimals=true`. Запрос `GET /api/trips?minSeats=abc` возвращает `400` и `{"status":400,"code":"invalid_request","fieldErrors":{}}`. Успешный запрос возвращает страницу с `TripResponse` выше; пустой результат - 200 `{"items":[],"page":0,"size":20,"totalElements":0}`.

Активная лента исключает прошедшее время и закрытые публикации. Для passenger нужны availableSeats > 0, для parcel - allowsParcels=true независимо от числа мест. Cargo - только OPEN до departureAt. В деталях старые записи доступны по ссылке, но действия ограничены статусом/временем.

### Популярные направления

`GET /api/directions/popular?role=client|driver` возвращает до 8 направлений. По умолчанию используется `client`: считаются будущие опубликованные поездки со свободными пассажирскими местами. Для `driver` считаются будущие открытые заявки пассажиров. Удалённые публикации и записи заблокированных пользователей исключаются, как в соответствующем поиске. Возраст публикации не ограничивается.

Направления группируются по ключам населённых пунктов и сортируются по числу доступных публикаций, при равенстве - по ключам маршрута. Пустые ключи исключаются. Карточка ведёт в поиск того же типа (`passenger` или `rides`) с теми же точками маршрута. Названия возвращаются в сохранённом виде.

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

Если подходящих направлений нет, возвращается `200 {"items":[]}`. Переход с карточки не ограничивает дату; пользователь может добавить её в поиске.

Общее редактирование публикаций не добавляется. Уменьшение/увеличение предлагаемых мест выполняется до отправления в PUBLISHED; менять исходную цену/точки/автомобиль/время нельзя. Повторная отмена уже отменённой записи возвращает её без повторных изменений; отмена завершённой - 409. Повторное завершение завершённой возвращает её; завершение отменённой - 409. Завершение доступно водителю после фактической перевозки; автоматическая отметка по часам не ставится.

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
| POST `/api/cargo-requests/{cargoRequestId}/offers` | Водитель с телефоном/авто, не автор; CargoOfferCreateRequest | 201 CargoOfferResponse, PENDING | 409 duplicate_offer/offer_rejected/publication_closed/vehicle_required/phone_required/vehicle_type_mismatch; 403 self_request |
| GET `/api/cargo-requests/{cargoRequestId}/offers` | Автор заявки; page/size | 200 страница CargoOfferResponse | 403 forbidden |
| GET `/api/my/cargo-offers` | Водитель; scope/page/size | 200 страница своих CargoOfferResponse | 401 authentication_required; 400 invalid_request |
| GET `/api/cargo-offers/{id}` | Водитель предложения или автор заявки; без тела | 200 CargoOfferResponse | 404 not_found |
| POST `/api/cargo-offers/{id}/accept` | Автор заявки; без тела | 200 CargoOfferResponse, ACCEPTED; родитель DRIVER_SELECTED | 409 driver_already_selected/publication_closed/invalid_state |
| POST `/api/cargo-offers/{id}/withdraw` | Водитель предложения; без тела | 200 CargoOfferResponse, WITHDRAWN | 409 invalid_state |
| POST `/api/cargo-offers/{id}/reject` | Автор заявки; без тела; только PENDING в открытой заявке | 200 CargoOfferResponse, REJECTED; заявка остаётся OPEN | 403 водителю предложения, 404 постороннему, 409 invalid_state/publication_closed |
| GET `/api/cargo-offers/{id}/contacts` | Участники принятого предложения; без тела | 200 TransportContactsResponse | 409 contacts_unavailable |

После изменения заявки интерфейс обновляет её и родительскую публикацию, получая актуальные места и статус с сервера.

Примеры коротких ответов (даты одинаковы по форме для создания и изменения):

```json
{"id":"6a2e9c41-7d53-4b80-a1f9-3c5e7b2d9046","tripId":"7b7f3d4a-7b0e-4c2a-9f5d-1e8a6b3c4d21","passenger":{"id":"4e7a2c91-6b53-4d80-a1f9-3c5e7b2d9046","name":"Клиент"},"status":"CONFIRMED","agreedPrice":"700.00","createdAt":"2026-10-04T12:10:00+06:00","updatedAt":"2026-10-04T12:11:00+06:00"}
```

```json
{"id":"8c4f2a71-5d93-4b60-a1e7-9c3e5b2d8046","tripId":"7b7f3d4a-7b0e-4c2a-9f5d-1e8a6b3c4d21","sender":{"id":"4e7a2c91-6b53-4d80-a1f9-3c5e7b2d9046","name":"Клиент"},"description":"Коробка с одеждой, 3 кг, 40 × 30 × 20 см","price":"300.00","status":"PRICE_OFFERED","createdAt":"2026-10-04T12:10:00+06:00","updatedAt":"2026-10-04T12:11:00+06:00"}
```

## 8. Статусы и атомарные изменения

| Объект | Значения enum и переходы |
| --- | --- |
| Trip | PUBLISHED → COMPLETED или CANCELLED |
| PassengerRequest | PENDING → CONFIRMED/REJECTED/CANCELLED/CLOSED; CONFIRMED → COMPLETED/CANCELLED |
| ParcelRequest | WAITING_PRICE → PRICE_OFFERED/REJECTED/CANCELLED/CLOSED; PRICE_OFFERED → CONFIRMED/REJECTED/CANCELLED/CLOSED; CONFIRMED → COMPLETED/CANCELLED |
| CargoRequest | OPEN → DRIVER_SELECTED/CANCELLED; DRIVER_SELECTED → COMPLETED/CANCELLED |
| CargoOffer | PENDING → ACCEPTED/NOT_SELECTED/WITHDRAWN/REJECTED; ACCEPTED сохраняется как результат выбора, дальнейшее состояние перевозки читается из CargoRequest |

Коды неизменны между языками. Переводы пользовательских статусов берутся из прототипа.

- Pending не резервирует место. Подтверждение атомарно проверяет поездку/время/места и занимает одно. `availableSeats = offeredSeats − число CONFIRMED` для действующей поездки; отмена подтверждённой заявки не может увеличить offeredSeats. Для завершённой истории учитываются также COMPLETED участия, чтобы не показывать искусственно свободные места.
- Один клиент не может иметь две PENDING/CONFIRMED заявки на одну поездку. Это проверяется транзакцией и частичным уникальным индексом БД. Повторное подтверждение уже CONFIRMED - 200 без нового списания; другие недопустимые переходы - 409.
- Повторная отмена CANCELLED - 200 без изменений. REJECTED/CLOSED/COMPLETED не превращаются в CANCELLED. В транзакции отмены поездки PENDING/CONFIRMED и незавершённые посылки отменяются; закрытые ранее сохраняются. При завершении подтверждённые получают COMPLETED, ожидающие - CLOSED.
- До departureAt разрешены создание и подтверждение. После времени PENDING пассажиры и WAITING_PRICE/PRICE_OFFERED посылки получают CLOSED. Проверка выполняется при каждом действии и чтении; плановая очистка может дополнять её, но не заменяет. Подтверждённые остаются до отмены/завершения.
- У груза нет дополнительного enum CLOSED: после departureAt `acceptingOffers=false`, ожидающие предложения получают NOT_SELECTED. OPEN может сохраняться как историческое состояние «исполнитель не выбран», но не попадает в активную ленту.
- Один водитель имеет не более одного PENDING/ACCEPTED предложения на грузовую заявку. При выборе одного предложения атомарно меняются оно, CargoRequest и остальные PENDING → NOT_SELECTED. Одновременный второй выбор - 409 driver_already_selected. Повторный выбор того же принятого предложения - 200 без изменений. Отзыв только PENDING, повтор WITHDRAWN - 200. Автор заявки может отклонить одно PENDING предложение (REJECTED): заявка остаётся OPEN, остальные предложения и приём новых сохраняются, отказ не считается отменой заказа. Повторное отклонение - 200 без изменений, принять отклонённое предложение нельзя (409 invalid_state). Водитель отклонённого предложения не может отправить новое по этой заявке (409 offer_rejected). Для выбранного водителя отмена выполняется через родительскую грузовую заявку.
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

Все ошибки используют эту форму: `status` соответствует HTTP, `code` - стабильный код, `fieldErrors` всегда объект (может быть пустым). Для бизнес-ошибки сервис выбрасывает `new ApiException(HttpStatus.CONFLICT, "no_seats")`. Проверки полей DTO - Jakarta Validation и `@Valid`; при сложной межполевой проверке возвращается соответствующий код, например password_mismatch. Исключения SQL/Java и стек не отправляются браузеру.

Коды профиля: `vehicle_in_use` - автомобиль нельзя изменить, пока он используется в действующей перевозке (раздел 12).

Коды восстановления пароля: `too_many_requests` (429), `reset_link_invalid`, `reset_link_expired`, `reset_link_used` (400) - раздел 19.

Коды модерации: `account_restricted`, `account_blocked` (403, в ответе есть поле `restriction`), `counterparty_unavailable`, `participant_not_blocked`, `restriction_already_active`, `restriction_not_active`, `cannot_restrict_admin` (409) - раздел 23.

Общие коды: `invalid_request`, `validation_failed`, `authentication_required`, `invalid_credentials`, `csrf_invalid`, `forbidden`, `not_found`, `method_not_allowed`, `unsupported_media_type`, `internal_error`. Коды fieldErrors: `required`, `invalid_email`, `invalid_length`, `out_of_range`, `invalid_precision`, `must_be_future`, `date_too_far`, `invalid`. Фронт переводит их на RU/KY и имеет общий текст для неизвестного кода. Локальные ошибки JS: `network_error`, `invalid_response`, `request_failed`.

Ограничение даты: во всех формах пользователя дату можно выбрать не позже чем через шесть календарных месяцев от сегодняшней даты по времени Бишкека, последний день включительно. Если такого числа в конечном месяце нет, берётся последний день месяца (31 октября - 30 апреля следующего года). Сервер проверяет `departureAt` поездок, заявок пассажиров, грузов и перевозки животных, `date` заявок на посылку, `pickupAt` предложений по посылке, `availableFrom` и `availableUntil` свободного транспорта, `date` заявки на свободный транспорт, а также параметр `date` в поиске поездок, пассажиров, грузов, животных, посылок и свободного транспорта. Более поздняя дата - 400 validation_failed с `fieldErrors: {"<поле>": "date_too_far"}`. Админские формы (ограничения пользователей, статистика, фильтры) это правило не затрагивает.

Для каждого адреса проверяются его успешный ответ по схеме, неправильное поле → 400, отсутствие сессии там, где она нужна → 401, чужой объект → 403/404, неверный статус → 409. Запрос без CSRF может получить 403 до проверки сессии; это ожидаемый порядок фильтров.

## 10. Карта

Поиск адресов использует Nominatim, маршруты - OSRM. Ключ населённого пункта одинаков для его адресов и обоих языков; правила ключей и настройки описаны в [maps.md](maps.md).

| Метод и адрес | Запрос | Успех | Ошибки |
| --- | --- | --- | --- |
| GET `/api/maps/places` | Все; `q`: 2-200 символов, `language`: ru/ky/en (по умолчанию ru) | 200 `{"items":[PlaceResponse]}`, максимум 10: поля LocationResponse плюс `name`, `type` (CITY, VILLAGE, AIRPORT, STATION, BUS_STATION, DISTRICT, PLACE) и `area`; пустой список, если нет совпадений | 400 invalid_request; 503 map_unavailable; 429 map_rate_limited |
| GET `/api/maps/route` | Все; `fromLatitude`, `fromLongitude`, `toLatitude`, `toLongitude`: координаты | 200 `{"geometry":{"type":"LineString","coordinates":[[74.5698,42.8746],[75.9911,41.4287]]},"distanceMeters":310000,"durationSeconds":18000}` | 422 route_not_found; 503 map_unavailable; 429 map_rate_limited |

Пример geometry показывает только формат: реальный ответ содержит все точки автомобильного маршрута поставщика, а не две точки прямой линии. В GeoJSON сначала долгота, затем широта. Distance/duration - неотрицательные числа. Карту отображает `frontend/src/components/RouteMap.tsx`. Лимиты запросов, таймауты и кеш описаны в [maps.md](maps.md). Произвольные URL поставщика из браузера сервер не принимает.

При сохранении публикации достаточно обеих LocationRequest; геометрию хранить не требуется. При сбое карты в подробностях остаются названия и координаты сохранённых точек, а маршрут помечается как недоступный.

## 11. Рейтинг и отзывы

Отзыв оставляет участник завершённой перевозки своему попутчику или исполнителю. Для пассажира и посылки нужна завершённая заявка, для груза - завершённая заявка с выбранным водителем. Водитель оценивает каждого пассажира или отправителя отдельно.

| Метод и адрес | Доступ | Результат |
| --- | --- | --- |
| `POST /api/passenger-requests/{id}/reviews` | Пассажир или водитель | Созданный отзыв, 201 |
| `POST /api/parcel-requests/{id}/reviews` | Отправитель или водитель | Созданный отзыв, 201 |
| `POST /api/cargo-requests/{id}/reviews` | Клиент или выбранный водитель | Созданный отзыв, 201 |
| `GET /api/passenger-requests/{id}/review` | Пассажир или водитель | Возможность оставить отзыв и свой отзыв |
| `GET /api/parcel-requests/{id}/review` | Отправитель или водитель | Возможность оставить отзыв и свой отзыв |
| `GET /api/cargo-requests/{id}/review` | Клиент или выбранный водитель | Возможность оставить отзыв и свой отзыв |
| `POST /api/parcel-orders/{id}/reviews` | Отправитель или выбранный водитель, после завершения | 201 ReviewResponse |
| `GET /api/parcel-orders/{id}/review` | Отправитель или выбранный водитель | 200 ReviewStateResponse |
| `POST /api/ride-requests/{id}/reviews` | Пассажир или выбранный водитель, после завершения | 201 ReviewResponse |
| `GET /api/ride-requests/{id}/review` | Пассажир или выбранный водитель | 200 ReviewStateResponse |
| `POST /api/free-transport-requests/{id}/reviews` | Клиент или водитель, после завершения | 201 ReviewResponse |
| `GET /api/free-transport-requests/{id}/review` | Клиент или водитель | 200 ReviewStateResponse |
| `GET /api/users/{id}/reviews?page=0&size=20` | Все | Отзывы о пользователе и рейтинг |
| `GET /api/reviews/ratings?userIds={uuid},{uuid}` | Все | Рейтинги пользователей, до 50 ID |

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

CSRF обязателен для POST. Новые адреса отзывов возвращают 403 для чужой существующей перевозки; прежние приватные адреса сохраняют своё правило 404.

Компоненты рейтинга и отзывов находятся в `frontend/src/components/Reviews.tsx`.

Рейтинг виден в ленте, подробностях и публичном профиле. Профиль показывает список отзывов с переключением страниц. В «Моих → Завершённые» участник оставляет отзыв или видит свою оценку. У автора публикации раздел «Отзывы участникам» загружает пассажиров и отправителей посылок либо выбранного водителя груза. Отменённые и незавершённые перевозки оценить нельзя.

## 12. Профиль, публичный профиль и «Мои»

### Изменение имени и автомобиля

`PATCH /api/account/name` меняет только имя; правила длины и обрезки пробелов те же, что при регистрации. Ответ - обновлённый AccountResponse. Новое имя сразу видно во всех публикациях и заявках, потому что UserSummaryResponse читает имя из аккаунта.

`PUT /api/account/vehicle` полностью заменяет данные автомобиля по правилам VehicleRequest. Если автомобиля нет - 409 `vehicle_required`; добавить его можно через POST. Если автомобиль используется в действующей перевозке - 409 `vehicle_in_use`, данные не меняются. Автомобиль считается используемым, если у владельца есть:

| Запись | Условие |
| --- | --- |
| Поездка | PUBLISHED: время отправления ещё не наступило либо остались подтверждённые пассажиры или посылки |
| Предложение по грузу | status = PENDING, родительская заявка OPEN и departureAt позже текущего времени |
| Предложение по грузу | status = ACCEPTED, родительская заявка DRIVER_SELECTED |
| Предложение по посылке или пассажирской заявке | PENDING у действующей OPEN-заявки либо ACCEPTED у DRIVER_SELECTED |
| Свободный транспорт | status = OPEN и availableUntil позже текущего времени |
| Запрос на свободный транспорт | status = ACCEPTED, независимо от снятия объявления или окончания его периода |

Проверка и изменение выполняются в одной транзакции под блокировкой автомобиля. При создании предложения на пассажирскую заявку и при его принятии проверяется вместимость; при нехватке мест возвращается 409 `vehicle_capacity_insufficient`.

Поездка, предложение и свободный транспорт сохраняют характеристики автомобиля отдельно от его профиля. После завершения редактирование машины не меняет прежние условия. Для существующих записей миграция сохраняет текущие данные автомобиля; изменения, сделанные до миграции, восстановить нельзя.

### Публичный профиль

`GET /api/users/{id}` доступен без входа. Пример ответа:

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

`completedTransports` считает завершённые перевозки в обеих ролях: опубликованные поездки, участие пассажиром, посылки в поездке, грузовые и пассажирские заявки, самостоятельные посылки и запросы на свободный транспорт. У водителя одна опубликованная поездка считается один раз независимо от числа пассажиров и посылок; у клиента каждый отдельный заказ считается один раз. Отменённые заказы и предложения, которые не были выбраны, не учитываются.

### Общая выдача карточек

`GET /api/my/activity?role=client&scope=active&section=orders&page=0&size=20` требует входа. Пользователь определяется по сессии.

| Параметр | Значения |
| --- | --- |
| `role` | `client` или `driver`, по умолчанию `client` |
| `scope` | `active` или `history`, по умолчанию `active` |
| `section` | `orders` или `publications`, по умолчанию `orders` |
| `page`, `size` | Общие правила пагинации из раздела 1 |

Ответ содержит готовые карточки с маршрутом, ценой, статусом, участником, автомобилем и количеством ожидающих откликов. `targetType` и `targetId` задают переход к подробностям. `review` задаёт участника и заказ для отзыва; `reviewTripId` позволяет отдельно загрузить участников завершённой поездки.

В активных сначала идут карточки, требующие ответа, затем согласованные и ожидающие. Внутри группы сортировка по `createdAt DESC, kind, id DESC`. История сортируется по тем же полям без приоритета групп. Фильтр применяется до пагинации. React запрашивает только выбранную страницу; участники для отзывов загружаются по кнопке и тоже постранично.

### Активные и завершённые записи в «Моих»

Адреса `/api/my/trips`, `/api/my/cargo-requests`, `/api/my/passenger-requests`, `/api/my/parcel-requests`, `/api/my/cargo-offers` принимают параметр `scope`:

- `scope=active` - только действующие записи;
- `scope=history` - только завершённые;
- без параметра - все записи, как раньше;
- другое значение - 400 `invalid_request`.

Фильтр применяется на сервере до разбиения на страницы, поэтому `totalElements` считается по отфильтрованному списку. Сортировка та же: `createdAt DESC, id DESC`.

| Запись | active | history |
| --- | --- | --- |
| Trip | PUBLISHED с departureAt позже текущего времени; PUBLISHED с прошедшим departureAt, если есть подтверждённый пассажир или посылка (CONFIRMED) | COMPLETED, CANCELLED; PUBLISHED с прошедшим departureAt без подтверждённых пассажиров и посылок |
| CargoRequest | OPEN с departureAt позже текущего времени; DRIVER_SELECTED | COMPLETED, CANCELLED; OPEN с прошедшим departureAt (исполнитель не выбран) |
| PassengerRequest | PENDING, CONFIRMED | COMPLETED, CANCELLED, REJECTED, CLOSED |
| ParcelRequest | WAITING_PRICE, PRICE_OFFERED, CONFIRMED | COMPLETED, CANCELLED, REJECTED, CLOSED |
| CargoOffer | PENDING; ACCEPTED, если родительская заявка DRIVER_SELECTED | NOT_SELECTED, WITHDRAWN, REJECTED; ACCEPTED, если родительская заявка COMPLETED или CANCELLED |

Прошедшая поездка без подтверждённых пассажиров и посылок переходит в history, в `/api/my/activity` она получает статус `EXPIRED`. Статус поездки и заявок при этом не меняется, заказ не завершается, комиссия не начисляется. Прошедшая поездка с подтверждённым пассажиром или посылкой остаётся в active, пока водитель не завершит или не отменит её по обычным правилам. Одна поездка всегда попадает только в один из двух списков. Перед фильтрацией выполняется та же проверка времени, что и при чтении: ожидающие заявки прошедших поездок получают CLOSED и попадают в history.

### Избранное

Для всех трёх операций требуется сессия. При изменениях передавайте CSRF.

| Метод и URL | Запрос | Ответ | Ошибки |
| --- | --- | --- | --- |
| POST `/api/favorites` | JSON с обязательными `listingType` и `listingId` (UUID объявления) | 200 FavoriteResponse. Повтор возвращает ту же запись | 400 `validation_failed`, 404 `listing_not_found` |
| GET `/api/favorites` | Без параметров | 200 массив своих FavoriteResponse, новые первыми | 401 `authentication_required` |
| DELETE `/api/favorites/{id}` | UUID записи избранного | 204 без тела | 404 `favorite_not_found` для чужой или уже удалённой записи |

Типы — `TRIP`, `CARGO_REQUEST`, `PARCEL_ORDER`, `PARCEL_REQUEST`, `RIDE_REQUEST`, `FREE_TRANSPORT`. Ответ содержит `id`, `listingType`, `listingId`, `requestType`, `addedAt`, `available`, `title`, `status`, `from`, `to`, `price`, `priceUnit`, `state`, `departureAt`, `date`, `weightKg`, `passengers`, `offeredSeats`.

Поля для карточки на странице «Избранное» берутся из текущего объявления. `departureAt` - время выезда с +06:00: у поездки, груза, заявки пассажира и посылки в поездке это время отправления, у свободного транспорта - начало доступности, у заявки на посылку - дата и время доставки, если время указано. Если у заявки на посылку указана только дата, она приходит в `date`, а `departureAt` равен `null`. `weightKg` заполняется у груза и заявки на посылку, `passengers` - у заявки пассажира, `offeredSeats` - у поездки. У недоступных записей все пять полей равны `null`.

`requestType` заполняется только для `CARGO_REQUEST`: `CARGO` для перевозки груза, `ANIMALS` для перевозки животных. Значение берётся из текущей заявки, поэтому ранее сохранённые записи получают его без повторного добавления. У остальных типов и у недоступных записей `requestType` равен `null`.

`priceUnit` заполняется только для `FREE_TRANSPORT`: `PER_HOUR`, `PER_TRIP` или `NEGOTIABLE`, берётся из текущего объявления. Для договорной стоимости `price` равен `null`, нулевая цена не подставляется. У остальных типов `priceUnit` равен `null`, формат их цены не меняется.

`state` — состояние объявления для карточки избранного, вычисляется сервером при каждом запросе из статуса и даты объявления. Новых статусов в объявлениях не появляется.

| `state` | Когда |
| --- | --- |
| `ACTIVE` | Объявление открыто и срок не прошёл, либо перевозка уже согласована (`DRIVER_SELECTED`, `BOOKED`, `CONFIRMED`) |
| `WITHDRAWN` | Статус `CANCELLED`, `WITHDRAWN`, `REJECTED` или `CLOSED` |
| `COMPLETED` | Статус `COMPLETED` |
| `EXPIRED` | Статус `OPEN`, `PUBLISHED`, `WAITING_PRICE` или `PRICE_OFFERED`, но прошли время отправления, дата доставки посылки или конец периода свободного транспорта |
| `DELETED` | Объявление удалено или снято модератором (`removed_at`). Ответ как у недоступной записи: `available=false`, `status=UNAVAILABLE` |

## 13. Самостоятельные заявки на посылку

Описание самостоятельных заявок на посылку и порядок проверки: [parcel-orders.md](parcel-orders.md).

`ParcelOrder` - публикация отправителя, для которой поездка и водитель ещё не выбраны. Она не связана с `ParcelRequest` к существующей поездке; адреса `/api/parcel-requests` не меняются.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| POST `/api/parcel-orders` | Вошедший с телефоном; ParcelOrderCreateRequest | 201 ParcelOrderResponse | 409 phone_required; 400 validation_failed |
| GET `/api/parcel-orders` | Все; fromLocalityKey, toLocalityKey, date, page, size | 200 страница ParcelOrderResponse | 400 invalid_request |
| GET `/api/parcel-orders/{id}` | Все | 200 ParcelOrderResponse | 404 not_found |
| GET `/api/my/parcel-orders` | Вошедший; page, size | 200 страница своих ParcelOrderResponse | 401 authentication_required; 400 invalid_request |
| POST `/api/parcel-orders/{id}/cancel` | Автор или выбранный водитель; без тела | 200 ParcelOrderResponse, CANCELLED | 403 forbidden; 404 not_found; 409 publication_closed |

Для изменяющих запросов требуется CSRF. Автомобиль и роль водителя для создания не нужны. Автор определяется по сессии. Ответ содержит только ID и имя отправителя, без телефона и email, включая ответы автору. Свой телефон автор получает через существующий `GET /api/account`.

ParcelOrderCreateRequest:

| Поле | Правило |
| --- | --- |
| from, to | Обязательные LocationRequest из раздела 3, включая localityKey |
| category | DOCUMENTS, CLOTHES, PHONE, PARTS, BOX, FOOD или OTHER; обязательно |
| description | Непустое описание до 1000 символов |
| weightKg | Десятичная строка от 0.001 до 999999999.999, до 3 знаков после точки |
| dimensions | Необязательная строка до 200 символов; пустая строка сохраняется как null |
| date | Дата YYYY-MM-DD, сегодня или позже по Asia/Bishkek; без времени и UTC-смещения |
| budget | Десятичная строка от 0.00 до 9999999999.99, до 2 знаков после точки |

Пример создания (при ручной проверке заменить дату на сегодняшнюю или будущую):

```json
{
  "from": {"label":"Бишкек","latitude":42.8746,"longitude":74.5698,"localityKey":"kg:bishkek","localityName":"Бишкек"},
  "to": {"label":"Каракол","latitude":42.4907,"longitude":78.3936,"localityKey":"kg:karakol","localityName":"Каракол"},
  "category":"CLOTHES",
  "description":"Коробка с одеждой",
  "weightKg":"3.000",
  "dimensions":"40 x 30 x 20 см",
  "date":"2026-10-20",
  "budget":"300.00"
}
```

ParcelOrderResponse содержит `id`, `sender: {id, name}`, `from`, `to`, `category`, `description`, `weightKg`, `dimensions`, `date`, `budget`, `status`, `active`, `createdAt`, `updatedAt`. Числа денег и веса выдаются строками с 2 и 3 знаками соответственно. Дата остаётся YYYY-MM-DD; createdAt/updatedAt имеют смещение +06:00.

Статусы посылки — `OPEN`, `DRIVER_SELECTED`, `COMPLETED` и `CANCELLED`. Открытая посылка принимает предложения до конца указанной даты по Бишкеку.

Поиск возвращает только active=true. Все фильтры необязательны и применяются совместно; date означает точное совпадение даты. Пустые localityKey считаются отсутствием фильтра, длина ключа ограничена 100 символами. Сортировка: date ASC, id ASC. «Мои» возвращает все состояния только автора, createdAt DESC, id DESC. Пагинация и формат страницы соответствуют разделу 1.

Открытую заявку до истечения срока отменяет автор, согласованную — любой из двух участников. Повтор отмены уполномоченным участником возвращает 200. Отмена просроченной открытой заявки даёт 409 `publication_closed`, завершённой участником — 409 `invalid_state` при наличии у него доступа к операции.

Ошибки полей соответствуют разделу 9. Прошедшая дата: `{"status":400,"code":"validation_failed","fieldErrors":{"date":"invalid"}}`; пустая категория: `category: required`. Неизвестный код категории, неверный формат даты/UUID или числа в JSON дают 400 invalid_request. Введённые значения формы должны сохраняться при ошибке; точная дата из сервера учитывается по Бишкеку.

### Предложения по самостоятельной посылке

Для всех методов нужна сессия. В POST тело требуется только при создании предложения. `price` — полная цена доставки, от 0 до 9999999999.99, до двух знаков после точки. `comment` необязателен, до 1000 символов. `pickupAt` — обязательное время забора в будущем. Дата забора по Бишкеку должна быть не позже даты доставки.

| Метод и URL | Кто и что передаёт | Успех | Ошибки сценария |
| --- | --- | --- | --- |
| POST `/api/parcel-orders/{parcelOrderId}/offers` | Водитель с телефоном и авто, JSON `{price, pickupAt, comment?}` | 201 ParcelOfferResponse, `PENDING` | 400 `validation_failed`, 403 `self_request`, 409 `duplicate_offer`, `offer_rejected` или `publication_closed` |
| GET `/api/parcel-orders/{parcelOrderId}/offers` | Автор публикации, `page` и `size` | 200 страница ParcelOfferResponse | 403 для другого пользователя |
| GET `/api/my/parcel-offers` | Свои предложения, `scope=active/history` или без фильтра, `page` и `size` | 200 страница ParcelOfferResponse | 400 `invalid_request` |
| GET `/api/parcel-offers/{id}` | Водитель предложения или отправитель | 200 ParcelOfferResponse | 404 для постороннего |
| POST `/api/parcel-offers/{id}/accept` | Автор публикации выбирает водителя | 200 ParcelOfferResponse, `ACCEPTED` | 403 для другого пользователя, 409 при выборе другого водителя или закрытии |
| POST `/api/parcel-offers/{id}/withdraw` | Водитель отзывает своё ожидающее предложение | 200 ParcelOfferResponse, `WITHDRAWN` | 403 для другого водителя, 409 при недопустимом переходе |
| POST `/api/parcel-offers/{id}/reject` | Отправитель отклоняет одно ожидающее предложение, публикация остаётся `OPEN` | 200 ParcelOfferResponse, `REJECTED` | 403 не отправителю, 409 `invalid_state` или `publication_closed` |
| GET `/api/parcel-offers/{id}/contacts` | Два участника после выбора и после завершения | 200 TransportContactsResponse | 409 `contacts_unavailable` до согласования; 404 для постороннего при действующем соглашении |
| POST `/api/parcel-orders/{parcelOrderId}/complete` | Выбранный водитель завершает перевозку не раньше `pickupAt` выбранного предложения | 200 ParcelOfferResponse выбранного предложения | 403 при отсутствии права, 404 для неизвестного ID, 409 departure_not_reached |

`ParcelOfferResponse` содержит `id` предложения, `parcelOrderId` публикации, `driver`, `vehicle`, `price`, `comment`, `status`, `createdAt` и `updatedAt`, а также `pickupAt`. После выбора водителя публикация переходит в `DRIVER_SELECTED`, остальные ожидающие предложения — в `NOT_SELECTED`. Правила отзывов, уведомлений и чата приведены в разделах 11, 26 и 29.

## 14. Заявки «Мне нужно ехать»

`RideRequest` - публикация пассажира, для которой поездка и водитель ещё не выбраны. Она не связана с `PassengerRequest` к существующей поездке; адреса `/api/trips/{tripId}/passenger-requests` не меняются. Подход согласован с заявками на посылку (#32): та же форма ответа, поле `active`, статус строкой и одинаковые правила отмены.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| POST `/api/ride-requests` | Вошедший с телефоном; RideRequestCreateRequest | 201 RideRequestResponse, OPEN | 409 phone_required; 400 validation_failed/invalid_request |
| GET `/api/ride-requests` | Все; fromLocalityKey, toLocalityKey, date, page, size | 200 страница RideRequestResponse | 400 invalid_request |
| GET `/api/ride-requests/{id}` | Все | 200 RideRequestResponse | 404 not_found |
| GET `/api/my/ride-requests` | Вошедший; page, size | 200 страница своих RideRequestResponse | 401 authentication_required; 400 invalid_request |
| POST `/api/ride-requests/{id}/cancel` | Пассажир или выбранный водитель; без тела | 200 RideRequestResponse, CANCELLED | 401 authentication_required; 403 forbidden; 404 not_found; 409 publication_closed |

Для изменяющих запросов требуется CSRF. Автомобиль и роль водителя не нужны. Автор определяется по сессии; ID пассажира в запросе не принимается.

RideRequestCreateRequest:

| Поле | Правило |
| --- | --- |
| `from`, `to` | Обязательные LocationRequest из раздела 3, включая localityKey |
| `departureAt` | Обязательно; ISO 8601 со смещением +06:00, позже текущего времени |
| `passengers` | Обязательно; целое от 1 до 8 |
| `baggage` | Обязательно; true или false |
| `desiredPrice` | Необязательно; цена за одного пассажира в сомах, десятичная строка от 0.00 до 9999999999.99, до 2 знаков после точки; null - цена не указана |
| `comment` | Необязательно; до 1000 символов; пустая строка сохраняется как null |
| `contactMethod` | Обязательно; CALL, WHATSAPP или TELEGRAM |
| `telegramContact` | Для TELEGRAM: имя, @username, ссылка t.me или международный номер. Если старый клиент пропускает поле, используется телефон пассажира на момент создания. |

Пример создания:

```json
{
  "from": {"label":"Бишкек","latitude":42.8746,"longitude":74.5698,"localityKey":"kg:bishkek","localityName":"Бишкек"},
  "to": {"label":"Нарын","latitude":41.4287,"longitude":75.9911,"localityKey":"kg:naryn","localityName":"Нарын"},
  "departureAt":"2026-10-20T11:00:00+06:00",
  "passengers":2,
  "baggage":true,
  "desiredPrice":"700.00",
  "comment":"Выезд утром",
  "contactMethod":"WHATSAPP"
}
```

RideRequestResponse содержит `id`, `passenger: {id, name}`, `from`, `to`, `departureAt`, `passengers`, `baggage`, `desiredPrice` (строка с 2 знаками или null), `comment`, `contactMethod`, `status`, `active`, `createdAt`, `updatedAt`. Даты выдаются со смещением +06:00. Телефон и email автора в ответ не входят ни для кого, в том числе для самого автора; свой телефон автор получает через `GET /api/account`. Способ связи показывается как предпочтение, без номера.

Статусы пассажирской заявки — `OPEN`, `DRIVER_SELECTED`, `COMPLETED` и `CANCELLED`. После отправления открытая заявка сохраняет `OPEN` и получает `active=false`.

Поиск возвращает только active=true. Все фильтры необязательны и применяются совместно; `date=YYYY-MM-DD` означает сутки Бишкека по departureAt. Пустые ключи считаются отсутствием фильтра. Сортировка: departureAt ASC, id ASC - ближайшие по времени сначала. «Мои» возвращает все состояния только автора, createdAt DESC, id DESC. Пагинация и формат страницы - по разделу 1.

Открытую заявку до истечения срока отменяет автор, согласованную — любой из двух участников. Повтор отмены уполномоченным участником возвращает 200. Отмена просроченной открытой заявки даёт 409 `publication_closed`, завершённой участником — 409 `invalid_state` при наличии у него доступа к операции.

Ошибки полей - по разделу 9: пустое обязательное поле - `required`; passengers вне 1-8 - `out_of_range`; прошедшее время - `departureAt: must_be_future`; отрицательная цена - `desiredPrice: out_of_range`, больше двух знаков после точки - `desiredPrice: invalid_precision`; время не в смещении +06:00 - `departureAt: invalid`; комментарий длиннее 1000 - `comment: invalid_length`. Неизвестный contactMethod, неверный формат даты, UUID или числа в JSON - 400 invalid_request.

### Предложения по заявке пассажира

Для всех методов нужна сессия. В POST тело требуется только при создании предложения. `price` — цена за одного пассажира, от 0 до 9999999999.99, до двух знаков после точки. `comment` необязателен, до 1000 символов. В автомобиле водителя должно хватать мест для всей группы.

| Метод и URL | Кто и что передаёт | Успех | Ошибки сценария |
| --- | --- | --- | --- |
| POST `/api/ride-requests/{rideRequestId}/offers` | Водитель с телефоном и авто, JSON `{price, comment?}` | 201 RideOfferResponse, `PENDING` | 400 `validation_failed`, 403 `self_request`, 409 `duplicate_offer`, `offer_rejected` или `publication_closed` |
| GET `/api/ride-requests/{rideRequestId}/offers` | Автор публикации, `page` и `size` | 200 страница RideOfferResponse | 403 для другого пользователя |
| GET `/api/my/ride-offers` | Свои предложения, `scope=active/history` или без фильтра, `page` и `size` | 200 страница RideOfferResponse | 400 `invalid_request` |
| GET `/api/ride-offers/{id}` | Водитель предложения или пассажир | 200 RideOfferResponse | 404 для постороннего |
| POST `/api/ride-offers/{id}/accept` | Автор публикации выбирает водителя | 200 RideOfferResponse, `ACCEPTED` | 403 для другого пользователя, 409 при выборе другого водителя или закрытии |
| POST `/api/ride-offers/{id}/withdraw` | Водитель отзывает своё ожидающее предложение | 200 RideOfferResponse, `WITHDRAWN` | 403 для другого водителя, 409 при недопустимом переходе |
| POST `/api/ride-offers/{id}/reject` | Пассажир отклоняет одно ожидающее предложение, публикация остаётся `OPEN` | 200 RideOfferResponse, `REJECTED` | 403 не пассажиру, 409 `invalid_state` или `publication_closed` |
| GET `/api/ride-requests/{rideRequestId}/contacts` | Два участника после выбора и после завершения | 200 TransportContactsResponse | 409 `contacts_unavailable` до согласования; 403 для постороннего при действующем соглашении |
| POST `/api/ride-requests/{id}/complete` | Выбранный водитель завершает перевозку не раньше `departureAt` | 200 RideRequestResponse со статусом COMPLETED | 403 при отсутствии права, 404 для неизвестного ID, 409 departure_not_reached |

`RideOfferResponse` содержит `id` предложения, `rideRequestId` публикации, `driver`, `vehicle`, `price`, `comment`, `status`, `createdAt` и `updatedAt`. После выбора водителя публикация переходит в `DRIVER_SELECTED`, остальные ожидающие предложения — в `NOT_SELECTED`. Правила отзывов, уведомлений и чата приведены в разделах 11, 26 и 29.

## 15. Дополнительные поля поездки и грузовой заявки (#48)

Закрывают пункты ТЗ 7, 8 и 33: водитель указывает все возможности одной поездки, клиент - нужны ли грузчики. Миграция `016-trip-cargo-extras` только добавляет колонки со значениями по умолчанию, существующие данные не меняются.

Новые поля `TripCreateRequest`:

| Поле | Правило |
| --- | --- |
| `allowsPickupAtAddress` | Необязательно; boolean, по умолчанию false. «Могу забрать пассажира по адресу» |
| `pickupArea` | Необязательно; до 200 символов, уточнение района или ориентира. Сохраняется только при allowsPickupAtAddress=true, иначе игнорируется и хранится null. Пустая строка сохраняется как null |
| `allowsSmallCargo` | Необязательно; boolean, по умолчанию false. «Могу взять небольшой груз». Допустимо только при allowsParcels=true: небольшой груз оформляется запросом на посылку (описание прототипа, 5.1) |

Новое поле `CargoRequestCreateRequest`:

| Поле | Правило |
| --- | --- |
| `loaders` | Необязательно; целое 0-3. Форма передаёт переключатель «Нужны грузчики»: 1 - нужны, 0 - не нужны. Старые значения 2 и 3 отображаются как «нужны». null или отсутствие поля - 0 |
| `lengthM`, `widthM`, `heightM` | Габариты груза в метрах: 0,01-30, до двух знаков после запятой. Если передано хотя бы одно, нужны все три: иначе `required`, вне диапазона `out_of_range`, больше двух знаков `invalid_precision`. Без габаритов обязателен текст `dimensions` |

Ответы: `TripResponse` дополнен полями `allowsPickupAtAddress`, `pickupArea` (строка или null), `allowsSmallCargo`; `CargoRequestResponse` - полями `loaders`, `lengthM`, `widthM`, `heightM` (строки или null). Поездки и грузовые заявки, созданные до миграции, возвращают false, null и 0.

Если габариты переданы отдельно, сервер сам заполняет `dimensions` текстом «2.5 × 1.2 × 0.8 м», поэтому старые экраны и админка показывают их без изменений. У заявок, созданных до миграции `034-cargo-dimensions.sql`, отдельные поля null, а `dimensions` остаётся прежним текстом.

Пример фрагмента запроса поездки:

```json
{
  "allowsParcels": true,
  "allowsSmallCargo": true,
  "allowsPickupAtAddress": true,
  "pickupArea": "Асанбай, 7 микрорайон"
}
```

Ошибки полей - по разделу 9: allowsSmallCargo=true без allowsParcels - 400 validation_failed с `allowsSmallCargo: requires_parcels`; pickupArea длиннее 200 - `pickupArea: invalid_length`; loaders вне 0-3 - `loaders: out_of_range`. В базе те же правила закреплены ограничениями CHECK.

Поиск (второй этап задачи): в `GET /api/trips` с `mode=parcel` добавляется необязательный параметр `smallCargo=true` - выдаются только поездки с allowsSmallCargo=true. Без параметра выдача не меняется: все поездки с allowsParcels=true. Параметр с `mode=passenger` или значение, отличное от true, - 400 invalid_request. Карточки поездок показывают отметки «Небольшой груз» и «Заберу по адресу», карточки грузовых заявок - число грузчиков, если оно больше 0.

## 15.1. Перевозка животных в пассажирской поездке

Задача: водитель указывает, разрешено ли пассажиру ехать с животным. Поле `allowsAnimals` в `TripCreateRequest` необязательное; если его нет, используется `false`. Значение сохраняется в таблице `trips` (`allows_animals`) и возвращается в `TripResponse`. Старые поездки получают `false` при применении миграции `020-trip-animal-setting`.

В `GET /api/trips` фильтр `allowsAnimals=true|false` доступен только в режиме `passenger` и может использоваться вместе с маршрутом, датой, минимальным количеством мест, максимальной ценой и типом автомобиля. Если параметр не передан, выдача не ограничивается этим условием; при `mode=parcel` передача фильтра возвращает `400 invalid_request`. Карточка поездки и подробности показывают «Животные разрешены/запрещены» (RU/KY). Это не заменяет отдельные заявки на перевозку животных по разделу 11 ТЗ: там водитель должен иметь автомобиль, помеченный как подходящий для перевозки животных.

Поле тела создания поездки: `"allowsAnimals": true`. Остальные обязательные поля указаны в разделе 3.

## 16. Заказы на обратный путь (#58)

ТЗ, раздел 32: «Выполнил заказ - найди заказ на обратный путь». Новых адресов, таблиц и миграций нет; блок работает на фронте (`frontend/src/publications/RelatedOrders.tsx`) и использует только существующие публичные адреса поиска.

Где показывается: в подробностях поездки со статусом COMPLETED - только её водителю; в подробностях грузовой заявки со статусом COMPLETED - только выбранному водителю (его предложение по этой заявке в статусе ACCEPTED). Пассажиры, клиенты и гости блок не видят.

Правило подбора:

| Что | Правило |
| --- | --- |
| Откуда | `fromLocalityKey` = населённый пункт назначения завершённой перевозки |
| Источники | `GET /api/ride-requests`, `GET /api/parcel-orders` и `GET /api/cargo-requests` с `vehicleType` = тип автомобиля водителя; для пассажирского типа транспорта грузовые заявки не запрашиваются |
| Запрос | `page=0`, `size=50`; адреса поиска уже возвращают только действующие записи, ближайшие сначала |
| Окно дат | 3 дня по времени Бишкека: сегодня, завтра, послезавтра. Для заявок «Мне нужно ехать» и грузов - дата `departureAt`, для посылок - `date` |
| Исключения | Свои заказы водителя (автор совпадает с текущим аккаунтом) |
| Порядок | Сначала заказы с `to.localityKey` = пункт отправления завершённой перевозки (обратно), затем остальные направления; внутри групп - по ближайшей дате и времени |

Каждая карточка ведёт в подробности заказа: `/details.html?type=ride|parcel|cargo&id=...`. Состояния блока: загрузка; список; пусто - «Заказов на обратный путь пока нет» и переход к общему поиску; ошибка - сообщение и кнопка «Повторить». Тексты - ключи `returnTrip.*` на RU и KY.

## 17. «Мой транспорт свободен» (#47)

API для [задачи #47](https://github.com/chrom3owlyota/SAPARGO/issues/47). Форма публикации доступна на `create.html?type=free-transport`, поиск на `/?mode=freeTransport`. Объявления автора находятся в разделе «Мои».

### Назначение

`FreeTransport` - отдельная публикация водителя о доступности его автомобиля. Она не создаёт поездку, грузовую заявку, бронирование или заказ. Существующие `/api/trips`, `/api/cargo-requests`, `/api/parcel-orders` и `/api/ride-requests` сохраняют свои контракты.

Первый этап включает публикацию, поиск, фильтры и снятие объявления. Второй добавляет запросы клиентов, работу с заказом, отдельный блок на главной и активные объявления в профиле водителя. API запросов описан ниже.

В первом этапе не добавляются фото, текущая локация, несколько районов/направлений и отдельное количество свободных мест. Способ связи поддерживается (раздел «Способ связи в публикациях»). Грузоподъёмность и вместимость берутся из автомобиля. Вместимость не показывает, сколько мест свободно. GPS, автоматическое продление и правило «свободен сейчас на 3 часа» в этот контракт не входят.

### Операции

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| POST `/api/free-transports` | Вошедший с автомобилем и телефоном; FreeTransportCreateRequest | 201 FreeTransportResponse, OPEN | 409 vehicle_required / phone_required; 400 validation_failed / invalid_request |
| GET `/api/free-transports` | Все; mode, fromLocalityKey, toLocalityKey, areaLocalityKey, date, vehicleType, page, size. Без mode с пунктами маршрута в выдачу попадают и объявления «в районе» пункта, если указан один пункт или оба совпадают, см. [search.md](search.md#свободный-транспорт) | 200 страница FreeTransportResponse | 400 invalid_request |
| GET `/api/free-transports/{id}` | Все, включая снятую или просроченную публикацию | 200 FreeTransportResponse | 404 not_found |
| GET `/api/my/free-transports` | Вошедший; scope, page, size | 200 страница собственных FreeTransportResponse | 401 authentication_required; 400 invalid_request |
| POST `/api/free-transports/{id}/withdraw` | Только автор; без тела | 200 FreeTransportResponse, WITHDRAWN | 401 authentication_required; 403 forbidden; 404 not_found; 409 publication_closed |

Автор и автомобиль определяются по сессии и существующей связи владельца с автомобилем. ID водителя/автомобиля и тип транспорта из создающего запроса не используются как источник данных или прав. При отсутствии автомобиля возвращается `vehicle_required`, затем проверяется телефон. Сессионная авторизация, CSRF, формат ошибок, UUID и пагинация соответствуют разделам 1, 2 и 9. Поиск и публичные подробности доступны гостю; создание, «Мои» и снятие требуют входа. Контакты по принятому запросу доступны через отдельный API, описанный ниже.

### Создание

| Поле | Правило |
| --- | --- |
| `mode` | Обязательно: ROUTE (маршрут) или AREA (район обслуживания) |
| `from`, `to` | Для ROUTE обязательны оба LocationRequest из раздела 3. Для AREA отсутствуют или null |
| `area` | Для AREA обязателен LocationRequest населённого пункта. Для ROUTE отсутствует или null. Одна публикация содержит один район либо один маршрут |
| `availableFrom` | Обязательно; ISO 8601 со смещением +06:00. Может быть раньше текущего времени для уже начавшейся доступности |
| `availableUntil` | Обязательно; ISO 8601 со смещением +06:00, строго позже availableFrom и текущего времени сервера |
| `conditions` | Необязательный текст до 1000 символов; пробелы по краям убираются, пустая строка сохраняется как null |
| `priceUnit` | Обязательно: PER_TRIP («За рейс»), PER_HOUR («За час») или NEGOTIABLE («Договорная») |
| `price` | При PER_TRIP/PER_HOUR обязательна десятичная строка 0.00-9999999999.99, не более 2 знаков после точки. При NEGOTIABLE отсутствует или null; переданная сумма отклоняется |

Период хранится как `[availableFrom, availableUntil)`: в момент окончания публикация уже не действует. Время хранится в `timestamptz`, выдаётся по Asia/Bishkek. Автоматически исправлять прошедшее окончание, менять смещение или округлять цену нельзя. Договорная цена означает `price=null`; `price="0.00"` при фиксированной единице означает бесплатную перевозку.

Смешение полей ROUTE и AREA отклоняется с ошибками соответствующих полей, лишние координаты не отбрасываются молча. Для AREA карта показывает выбранный населённый пункт, для ROUTE - выбранные точки и маршрут.

Пример создания маршрута (для проверки заменить даты на подходящий будущий период):

```json
{
  "mode": "ROUTE",
  "from": {
    "label": "Бишкек",
    "latitude": 42.8746,
    "longitude": 74.5698,
    "localityKey": "kg:bishkek",
    "localityName": "Бишкек"
  },
  "to": {
    "label": "Нарын",
    "latitude": 41.4287,
    "longitude": 75.9911,
    "localityKey": "kg:naryn",
    "localityName": "Нарын"
  },
  "area": null,
  "availableFrom": "2026-10-23T09:00:00+06:00",
  "availableUntil": "2026-10-23T18:00:00+06:00",
  "conditions": "Могу перевезти мебель",
  "priceUnit": "PER_TRIP",
  "price": "2000.00"
}
```

Для AREA вместо from/to передаётся `area` с теми же полями LocationRequest; from/to - null. При договорной цене передаются `priceUnit="NEGOTIABLE"` и `price=null`.

### Ответы и состояние

`FreeTransportResponse`: `id`, `driver` (UserSummaryResponse: id/name), `vehicle` (PublicVehicleResponse), `mode`, `from`, `to`, `area`, `availableFrom`, `availableUntil`, `conditions`, `priceUnit`, `price`, `status`, `active`, `createdAt`, `updatedAt`. Неиспользуемые точки - null. Цена выдаётся строкой с двумя знаками либо null. Телефон, email и госномер отсутствуют во всех этих ответах, в том числе ответах автору; свои контакты автор получает через `/api/account`.

Статусы публикации: OPEN («Опубликовано»), BOOKED («Транспорт занят»), WITHDRAWN («Снято с поиска») и COMPLETED («Перевозка завершена»). Статусы хранятся строкой, без PostgreSQL enum. `active=true` означает OPEN с availableUntil позже текущего времени. Сюда входят как уже начавшаяся, так и будущая доступность: это признак действующей публикации, а не утверждение, что машина свободна прямо сейчас. Отдельный статус истечения срока не вводится.

Истечение времени не требует фонового задания: поиск и поле active вычисляются по текущему времени сервера. Просроченная OPEN остаётся в «Моих» и доступна по прямой ссылке с active=false.

### Поиск и «Мои»

- Все фильтры необязательны и сочетаются по AND. `mode` - ROUTE/AREA; `vehicleType` - код типа транспорта из справочника `VEHICLE_TYPE`.
- `fromLocalityKey` и/или `toLocalityKey` ищут только ROUTE с точным совпадением переданных ключей. `areaLocalityKey` ищет только AREA с совпадением ключа населённого пункта.
- Смешение areaLocalityKey с fromLocalityKey/toLocalityKey или несовместимый mode - 400 invalid_request. Пустые строки ключей считаются отсутствием фильтра, непустые ограничены 100 символами.
- Поиск всегда возвращает только active=true. Без mode и географических фильтров допускаются оба вида публикаций.
- `date=YYYY-MM-DD` означает пересечение периода доступности с сутками Бишкека, а не совпадение даты начала: availableFrom < начало следующего дня и availableUntil > начало выбранного дня. Прошедшая календарная дата возвращает пустую страницу. Для сегодняшней даты уже закончившиеся публикации исключаются общим условием active=true.
- Сортировка поиска: availableFrom ASC, id ASC. Уже начавшаяся доступность идёт перед будущей, затем ближайшее начало первым. Конец интервала не включён: окончание ровно в 00:00 следующего дня не создаёт доступность в этот следующий день.
- «Мои» использует автора из сессии; сортировка createdAt DESC, id DESC. Без scope возвращаются все свои публикации; scope=active - active=true, scope=history - занятые, завершённые, снятые или просроченные. Принятые заказы остаются в активных запросах. Другие значения scope дают 400 invalid_request.
- Страница: `{"items":[],"page":0,"size":20,"totalElements":0}`; ограничения page/size из раздела 1. TotalElements вычисляется с теми же фильтрами.

### Снятие, автомобиль и сохранность

Снять действующую или занятую публикацию (OPEN или BOOKED) может только автор. Проверка авторства предшествует проверке состояния: посторонний всегда получает 403 forbidden, включая уже снятую запись. Повторное снятие WITHDRAWN возвращает её без изменения status и updatedAt, в том числе после окончания периода. Снять просроченную OPEN - 409 publication_closed; она уже исключена из поиска. Параллельные снятия блокируют одну строку на время изменения и не создают повторных переходов. Физического удаления нет.

Данные автомобиля берутся из связанного Vehicle; снимок для истории не создаётся. Изменение автомобиля возвращает 409 vehicle_in_use, пока у него есть открытое непросроченное объявление свободного транспорта или принятый незавершённый запрос. Снятие объявления и окончание его периода не снимают запрет, если заказ ещё принят. После завершения или отмены заказа изменение разрешается, если автомобиль не занят в других объявлениях или перевозках.

Создание объявления, принятие запроса и изменение автомобиля используют блокировку строки автомобиля. Это не позволяет параллельному изменению машины обойти проверку занятости.

Таблица, ограничения и индексы добавлены миграцией `015-free-transports.yaml`. Она подключается автоматически через `includeAll` в `master.yaml` и не зависит от миграций 013/014.

### Ошибки и интерфейс

Ошибки полей возвращаются как 400 validation_failed с `fieldErrors`: обязательное поле - required; несовместимые поля режима, смещение времени или price при NEGOTIABLE - invalid; слишком длинный conditions - invalid_length; отрицательная/слишком большая цена - out_of_range; больше двух знаков - invalid_precision; availableUntil не позже availableFrom - invalid; availableUntil не позже текущего времени - must_be_future. Неверные форматы JSON, UUID, даты, числа и неизвестные enum - 400 invalid_request. Для параметров поиска, несовместимых фильтров и пагинации используется 400 invalid_request.

Форма доступна на `/create.html?type=free-transport`, подробности - на `/details.html?type=free-transport&id={id}`. После входа пользователь возвращается к созданию публикации. Реализованы кнопка публикации, режим поиска, тексты RU/KY и сохранение введённых значений при ошибке и смене языка. Для ошибки `conditions: invalid_length` форма показывает ограничение в 1000 символов. Клиент может отправить запрос из подробностей. После принятия участники могут открыть контакты.

### Проверки

Сервис и контроллер проверяются в `FreeTransportServiceImplTest` и `FreeTransportControllerTest`. `FreeTransportIntegrationTest` использует PostgreSQL и запускается на отдельной базе `sapargo_test` по инструкции README. Проверки запросов в этом же классе охватывают права участников, контакты, отмену, завершение и одновременное принятие двух запросов.

1. Создать ROUTE с фиксированной ценой и AREA с договорной; проверить поля, карту, подробности и «Мои».
2. Проверить отсутствие автомобиля/телефона, смешение точек режимов, пустые обязательные поля, границы цены, длину условий и неверный период.
3. Найти публикации по каждому фильтру и их сочетаниям, проверить пагинацию и стабильную сортировку; отдельно период через полночь, несколько дней и окончание ровно в полночь.
4. Проверить гостя, автора и другого пользователя: свои списки недоступны чужим, снятие чужой публикации запрещено, контакты доступны только участникам принятого или завершённого заказа.
5. Проверить повторное и параллельное снятие, неизменность updatedAt при повторе, исчезновение снятой/просроченной записи из поиска и сохранение истории.
6. Проверить 409 vehicle_in_use при открытом объявлении и принятом заказе, в том числе после снятия или истечения объявления. Проверить параллельное создание публикации и изменение автомобиля; после завершения или отмены заказа учитывать остальные действующие перевозки.
7. Проверить реальные сценарии через интерфейс и PostgreSQL, RU/KY, ширину 360 px и сохранение после перезапуска; выполнить существующие серверные проверки и применимые браузерные проверки общих страниц.

### Запросы на свободный транспорт

Клиент отправляет дату перевозки (`date`, YYYY-MM-DD), описание груза (`description`, до 1000 символов) и необязательный комментарий (`comment`, до 1000 символов). Дата должна пересекаться с периодом доступности по времени Бишкека и не быть в прошлом. Нужен телефон в аккаунте. Запрос на свою, снятую, занятую или просроченную публикацию запрещён. У клиента может быть один ожидающий или принятый запрос на публикацию.

| Метод и адрес | Действие |
| --- | --- |
| POST `/api/free-transports/{id}/requests` | Отправить запрос |
| GET `/api/free-transports/{id}/requests` | Запросы к объявлению, только водитель |
| GET `/api/my/free-transport-requests` | Свои входящие и исходящие запросы; `scope=active/history`, необязательный `freeTransportId`, `page`, `size` |
| POST `/api/free-transport-requests/{id}/accept` | Принять, только водитель |
| POST `/api/free-transport-requests/{id}/reject` | Отклонить ожидающий запрос, только водитель |
| POST `/api/free-transport-requests/{id}/cancel` | Отменить ожидающий или принятый запрос, любая сторона |
| POST `/api/free-transport-requests/{id}/complete` | Завершить принятый заказ, только водитель |
| GET `/api/free-transport-requests/{id}/contacts` | Контакты участников принятого или завершённого заказа |
| GET `/api/users/{id}/free-transports` | Действующие объявления водителя, публичная страница с `page` и `size` |

Ответ запроса содержит `id`, `freeTransportId`, `client` (id/name), `date`, `description`, `comment`, `status`, `createdAt`, `updatedAt`. Контактов в нём нет. Списки возвращают PageResponse и сортируются по createdAt DESC, id DESC. Список запросов к объявлению доступен только его автору; остальные видят лишь свои запросы в `/api/my/free-transport-requests`. Чужой запрос недоступен по ID.

Состояния запроса: PENDING, ACCEPTED, REJECTED, CANCELLED, COMPLETED, CLOSED. Принять можно только один запрос: публикация становится BOOKED, исчезает из поиска, главной страницы и публичного профиля, остальные ожидающие запросы закрываются. Завершение заказа переводит публикацию в COMPLETED. Отмена принятого заказа переводит её в WITHDRAWN; автоматического возврата в поиск нет.

Снятие публикации закрывает ожидающие запросы, но сохраняет принятый заказ. При истечении периода публикации или даты запроса оставшийся PENDING выдаётся как CLOSED и попадает в историю. Принятый заказ можно завершить или отменить после истечения публикации. Повтор того же конечного действия не меняет запись; несовместимое действие возвращает 409 invalid_state. Параллельные изменения блокируют публикацию перед запросом.

В активных запросах находятся PENDING с действующим сроком и ACCEPTED; остальные находятся в истории. Контакты доступны только клиенту и водителю при ACCEPTED или COMPLETED. После отмены выдача контактов прекращается. Цена и её единица берутся из объявления; договорная цена согласуется участниками после принятия, оплаты внутри этого сценария нет.

Изменение схемы добавляется отдельной миграцией `017-free-transport-requests.yaml`. Миграция 015 сохраняется. На главной странице свободный транспорт отображается отдельным блоком, в профиле водителя - отдельным списком действующих публикаций.

## 18. Подходящие заказы для поездки водителя (#57)

Водитель, опубликовавший поездку, видит открытые заказы, которые совпадают с её направлением и датой: заявки «Мне нужно ехать» (раздел 14), заявки на посылку (раздел 13) и грузовые заявки. Одна поездка используется сразу для пассажиров, посылок и грузов (ТЗ, разделы 31 и 33). Новых таблиц и миграций нет: подбор только читает существующие записи.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/trips/{id}/matches` | Только водитель этой поездки; без параметров | 200 TripMatchesResponse | 401 authentication_required; 403 forbidden; 404 not_found; 409 publication_closed |

Проверки выполняются по порядку: поездка существует (иначе 404), текущий пользователь - её водитель (иначе 403), поездка в статусе PUBLISHED и её время отправления ещё не наступило (иначе 409 publication_closed). Чужой пользователь получает 403 и не видит подбор по чужой поездке.

TripMatchesResponse:

```json
{
  "tripId": "0f8b3c1e-6a2d-4c55-9d7e-3b1f2a4c5d6e",
  "dateFrom": "2026-10-25",
  "dateTo": "2026-10-27",
  "availableSeats": 3,
  "rideRequests": [],
  "parcelOrders": [],
  "cargoRequests": []
}
```

| Поле | Значение |
| --- | --- |
| `tripId` | ID поездки |
| `dateFrom`, `dateTo` | Окно дат подбора включительно, даты Бишкека: день отправления поездки −1 и +1 |
| `availableSeats` | Свободные места поездки: offeredSeats минус подтверждённые и завершённые места, как в TripResponse |
| `rideRequests` | До 20 RideRequestResponse (раздел 14) |
| `parcelOrders` | До 20 ParcelOrderResponse (раздел 13) |
| `cargoRequests` | До 20 CargoRequestResponse |

Правила подбора:

- Направление: localityKey пункта отправления и пункта назначения заказа совпадают с localityKey поездки.
- Окно дат: от дня отправления поездки −1 до дня отправления +1 по Бишкеку. Для заявок «Мне нужно ехать» и грузовых заявок сравнивается `departureAt`, для заявок на посылку - `date`.
- Только открытые и действующие заказы: RideRequest и CargoRequest в статусе OPEN с departureAt позже текущего времени; ParcelOrder в статусе OPEN с date не раньше сегодняшнего дня. Отменённые, завершённые, с выбранным водителем и просроченные заказы не попадают в подбор.
- Свои заказы водителя не попадают в подбор.
- Возможности поездки (ТЗ, раздел 33):
    - заявки «Мне нужно ехать» - только если availableSeats больше 0 и `passengers` заявки не больше availableSeats;
    - заявки на посылку - только если в поездке allowsParcels=true;
    - грузовые заявки - только если `vehicleType` заявки совпадает с типом автомобиля поездки.
- Если условие не выполнено, соответствующий список пустой, а не ошибка.
- Сортировка в каждом списке: ближайшие сначала - departureAt ASC, id ASC; для посылок date ASC, id ASC. В каждом списке не больше 20 записей.

Отклик на найденный заказ идёт по существующим сценариям в подробностях заказа. Автоматический подбор по ближайшим точкам маршрута, GPS, уведомления о новых совпадениях и обратный рейс в задачу не входят; обратный рейс описывается отдельно для завершённых перевозок.


## 19. Восстановление пароля по email (#74)

Страница `/reset-password.html` открыта без входа. На странице входа есть ссылка «Забыли пароль?». Все запросы - POST с CSRF, тело JSON, успешный ответ - `204 No Content` без тела.

| Метод и адрес | Тело | Назначение |
| --- | --- | --- |
| `POST /api/auth/password-reset` | `{"email":"name@example.com"}` | Запросить письмо со ссылкой |
| `POST /api/auth/password-reset/check` | `{"token":"..."}` | Проверить ссылку при открытии страницы; ссылку не расходует |
| `POST /api/auth/password-reset/confirm` | `{"token":"...","password":"...","passwordConfirmation":"..."}` | Задать новый пароль |

Запрос письма:

- Ответ `204` одинаковый для существующего и неизвестного email; письмо уходит только существующему аккаунту на языке аккаунта (RU/KY).
- Не больше одного запроса в минуту на один email (без учёта регистра), иначе `429 too_many_requests`. Ограничение работает на сервере для любого email, поэтому не раскрывает, есть ли аккаунт.
- Ссылка в письме: `{APP_URL}/reset-password.html#token=...`. Токен передаётся во фрагменте `#`, поэтому не попадает в журналы сервера и заголовок Referer.
- Если письмо не отправилось, пароль не меняется, выданная ссылка сразу становится недействительной, в лог пишется только id пользователя и тип ошибки.

Сброс пароля по ссылке (отдельно от смены с текущим паролем в профиле):

- Требования к паролю те же, что при регистрации: 8-64 символа, не больше 72 байт в UTF-8. Ошибки: `fieldErrors.password = invalid_length`, `fieldErrors.passwordConfirmation = password_mismatch`; ссылка при этом остаётся действующей.
- Ссылка действует 30 минут и срабатывает один раз. Ошибки ссылки: `reset_link_invalid` - не найдена, `reset_link_expired` - истёк срок, `reset_link_used` - уже использована или отменена.
- После успешной смены: пароль сохраняется как BCrypt-хеш, все неиспользованные ссылки аккаунта помечаются использованными, `users.session_version` увеличивается на 1. Пользователь входит обычным способом.

Токен связан с `user_id` при выдаче. При подтверждении пользователя определяет токен, а не активная сессия, введённый email или данные другого аккаунта. Публичная форма может запрашивать email другого аккаунта — письмо отправляется только на его привязанный адрес. Результат проверки BR-06 на двух аккаунтах: [account-credentials-checks.md](account-credentials-checks.md).

Завершение сессий: при входе в сессию записывается текущий `session_version` пользователя. Для каждого запроса `/api/**` с вошедшим пользователем фильтр сравнивает его со значением в базе; при расхождении сессия удаляется, и запрос обрабатывается как анонимный (`401 authentication_required` для закрытых адресов).

Хранение: таблица `password_reset_tokens` (миграция `018-password-reset`) - `user_id`, `token_hash` (SHA-256 токена, сам токен не хранится), `expires_at`, `used_at`, `created_at`. Настройка SMTP - в README, раздел «Отправка писем: восстановление пароля».

20. Самостоятельные заявки на перевозку животных (#55)

Заявка на перевозку животных - отдельный сценарий, а не настройка обычной пассажирской поездки. Внутри БД она использует ту же сущность `CargoRequest`, но с `requestType=ANIMALS`; обычные грузовые заявки имеют `requestType=CARGO`. В поиске эти типы разделены, поэтому заявка на животных не появляется в ленте обычного груза. Записи, созданные до миграции `018-animal-transport`, получают `requestType=CARGO`.

| Метод и путь | Доступ и назначение |
| --- | --- |
| `POST /api/animal-requests` | Клиент с телефоном; создание заявки |
| `GET /api/animal-requests` | Публичный поиск с необязательными `fromLocalityKey`, `toLocalityKey`, `date=YYYY-MM-DD`, `vehicleType`, `serviceCategory`, `page`, `size`; фильтры действуют совместно |
| `GET /api/animal-requests/{id}` | Публичные подробности заявки типа ANIMALS; другой тип возвращает 404 |
| `GET /api/animal-requests/{id}/recipient` | Закрытые данные; отправитель или выбранный водитель по правилам раскрытия контактов; 200 AnimalRecipientResponse, постороннему 404 |
| `PATCH /api/animal-requests/{id}/recipient` | Только отправитель до выбора водителя и времени отправления; тело `{recipient: AnimalRecipientRequest}`, сессия + CSRF; 200 AnimalRecipientResponse, при закрытом редактировании 409 recipient_edit_closed |
| `GET /api/my/animal-requests` | Авторизованный пользователь; свои заявки на животных |
| `POST /api/animal-requests/{id}/cancel` | Автор или выбранный водитель; правила отмены такие же, как у `/api/cargo-requests/{id}/cancel` |
| `POST /api/animal-requests/{id}/complete` | Только выбранный водитель; правила завершения такие же, как у грузовой заявки |

Пример тела `POST /api/animal-requests`:

```json
{
  "from": {"label":"Бишкек","latitude":42.8746,"longitude":74.5698,"localityKey":"example:b:g","localityName":"Бишкек"},
  "to": {"label":"Нарын","latitude":41.4287,"longitude":75.9911,"localityKey":"example:n:g","localityName":"Нарын"},
  "departureAt":"2026-11-08T11:00:00+06:00",
  "animalType":"SHEEP",
  "animalCount":12,
  "vehicleType":"TRUCK",
  "budget":"8000.00",
  "comment":null
}
```

`animalType` принимает HORSES, COWS, SHEEP, GOATS или OTHER. `animalCount` - целое число от 1 до 10 000 на одну заявку: верхний предел учитывает партии мелких животных, включая птицу и мальков; дробное, нулевое и отрицательное значения не принимаются. `departureAt` должен быть в будущем и иметь смещение +06:00. `comment` и фотографии необязательны. Фотографии заявки на животных загружаются тем же API `/api/photos` с `ownerType=CARGO_REQUEST`, как описано в разделе «Фотографии (задача #56)». У заявки на животных `cargoType`, `weightKg` и `dimensions` не требуются и хранятся как null. Для обычных грузовых заявок обязательность этих полей сохраняется; правила целостности закреплены в БД ограничением CHECK.

Водитель может отправить предложение через существующий `POST /api/cargo-requests/{id}/offers` только если тип его автомобиля точно совпадает с `vehicleType` заявки и у автомобиля установлено `supportsAnimalTransport=true`. Проверка выполняется на сервере. Перед принятием ожидающего предложения сервер повторно проверяет тип и отметку; после снятия отметки ожидающее предложение нельзя принять (`409 vehicle_not_suitable_for_animals`). Уже принятое предложение и заказ не отменяются, если водитель позже снимет отметку. Остальные предложения при выборе перевозчика закрываются по существующим правилам: PENDING → NOT_SELECTED, заявка получает DRIVER_SELECTED и исчезает из открытого поиска. Контакты выдаются только участникам после выбора перевозчика в разрешённом статусе. Предложение на собственную заявку запрещено существующей проверкой self-request.

`VehicleRequest`, `VehicleResponse` и `PublicVehicleResponse` включают `supportsAnimalTransport`. Для существующих автомобилей значение новой колонки - false; поле не включается автоматически при создании новых автомобилей. Менять только этот флаг можно и во время действующей перевозки, чтобы разрешить его снятие, не изменяя остальные данные автомобиля; такое изменение не аннулирует уже принятый заказ.

Данные получателя описаны в [animal-recipient.md](animal-recipient.md). Для другого человека при создании передаётся `recipient: {type: "OTHER", name, phone, phoneCountry, handoverComment}`. Для SENDER имя и телефон копируются из аккаунта отправителя и сохраняются как снимок. Публичные ответы и поиск не содержат данных получателя; отправитель читает их отдельным защищённым GET, выбранный водитель — через разрешённый доступ к контактам. Старые строки имеют `recipient.type=null` и отображаются как «Получатель не указан». Редактирование после выбора водителя запрещено.

## Фотографии (задача #56)

Файлы хранятся на диске в каталоге `sapargo.photos.storage-dir` (переменная окружения `SAPARGO_PHOTOS_DIR`, по умолчанию `./var/photos`). В PostgreSQL записываются только UUID фотографии, владелец, сгенерированный сервером ключ, определённый по содержимому MIME-тип, размер и дата создания. Исходное имя файла не используется как путь и не определяет формат. Все изменяющие запросы требуют сессию и CSRF.

Допустимые значения `ownerType`: `PROFILE`, `VEHICLE`, `CARGO_REQUEST`, `PARCEL_ORDER`, `PARCEL_REQUEST`. `PROFILE` - аватар аккаунта; `VEHICLE` - фотографии автомобиля (используются и в публикациях свободного транспорта); `CARGO_REQUEST` - обычная грузовая заявка или заявка `ANIMALS`; `PARCEL_ORDER` - отдельное объявление о посылке; `PARCEL_REQUEST` - запрос посылки в поездке. Фотографии транспортного объявления не дублируются: используется `VEHICLE` соответствующей машины.

Файл должен быть настоящим JPEG, PNG или WebP, не пустым и размером не более 5 МБ (5 242 880 байт). Проверяются сигнатуры и внутренняя структура файла, все три формата декодируются с ограничением размеров; расширение и заявленный браузером MIME-тип не считаются доказательством формата. Для профиля допускается ровно одна фотография; загрузка нового аватара атомарно заменяет прежний. Для каждого другого объекта предел - 6 фотографий. Запрос с несколькими файлами использует повторяющееся multipart-поле `files`; общий размер multipart-запроса ограничен 32 МБ. Сервер генерирует имена файлов UUID и разрешает чтение только через API по UUID метаданных.

| Метод и адрес | Доступ и поля | Ответ и особенности |
| --- | --- | --- |
| GET `/api/photos?ownerType=VEHICLE&ownerId={uuid}` | Все; владелец объекта должен существовать | 200 - массив `PhotoResponse` в стабильном порядке `createdAt ASC, id ASC`. Для `PARCEL_REQUEST` список доступен только отправителю и водителю связанной поездки; постороннему возвращается 404 |
| POST `/api/photos` | Вошедший; `multipart/form-data`: `ownerType`, `files` (повторяемое поле; максимум 6 файлов). `ownerId` обязателен для всех типов кроме `PROFILE`; для аватара необязателен, а если передан - должен совпадать с текущим аккаунтом | 201 - массив `PhotoResponse`. Только владелец может загружать файлы; при `PROFILE` заменяется текущий аватар |
| PUT `/api/photos/{photoId}` | Владелец фото; `multipart/form-data`, поле `file` - ровно один файл | 200 - обновлённый `PhotoResponse`. При ошибке в формате/размере или сохранении исходная фотография остаётся действующей |
| DELETE `/api/photos/{photoId}` | Владелец фото | 204 без тела. Файл сначала переносится во временную карантинную запись; при откате транзакции он восстанавливается, после подтверждения удаления удаляется физически. Остатки после аварийного завершения сверяются с БД при запуске |
| GET `/api/photos/{photoId}/content` | Чтение фотографии соответствующего объекта | 200 - байты с серверным `Content-Type`, `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Cache-Control: no-store`. Прямая ссылка для фото `PARCEL_REQUEST` также проверяется по текущему пользователю |

`PhotoResponse`: `id` (UUID), `url` (относительный путь к `content`), `contentType` (`image/jpeg`, `image/png`, `image/webp`), `sizeBytes`, `createdAt`.

Возможные ошибки: `400 photo_required`, `400 photo_invalid_format`, `400 photo_invalid_content`, `400 photo_read_failed`, `400 owner_required`, `400 invalid_multipart_request`, `401 authentication_required`, `403 forbidden`, `404 not_found`, `409 photo_limit_reached`, `413 photo_too_large`, `500 photo_storage_failed`. В ответе ошибки используется общий формат `ApiErrorResponse`, а где применимо - поле `fieldErrors.file`. Ошибка `photo_limit_reached` означает превышение лимита на объект или недопустимое число фото для аватара. При полном или неуспешном запросе новые временные файлы удаляются; при неудачной замене прежняя запись и файл не меняются.

Фотографии `PARCEL_REQUEST` приватны: прочитать список или содержимое может только отправитель этой заявки либо водитель соответствующей поездки. Удаление и замена доступны только отправителю как владельцу заявки. Проверка выполняется сервером как при запросе списка, так и по прямой ссылке на байты, а не только скрытием элементов в интерфейсе.

## 21. Раздел администратора, этап 1 (#72)

Первый этап админ-панели по ТЗ, раздел 26: защищённый вход, список пользователей с поиском и просмотр профиля и автомобиля без изменения. Ограничения пользователей, снятие объявлений, разбор заказов и журнал действий описаны в разделе 23. Жалобы описаны в разделе 24.

Роль `ADMIN` добавляется миграцией `018-admin-role` в таблицу `roles` рядом с CLIENT и DRIVER. Администратор входит через общую форму `/auth.html`; отдельной формы и отдельного пароля нет. Роль хранится в `user_roles`, поэтому сохраняется после повторного входа и перезапуска приложения. Новая роль учитывается после следующего входа: права текущей сессии назначаются при входе.

Получить роль через API нельзя: регистрация выдаёт только CLIENT (и DRIVER при указании автомобиля), изменение профиля и автомобиля роль ADMIN не выдаёт и не принимает. Первый администратор назначается при запуске приложения: если задана переменная окружения `SAPARGO_ADMIN_EMAIL` (свойство `sapargo.admin.email`), аккаунту с этим email добавляется роль ADMIN. Аккаунт должен быть уже зарегистрирован обычным способом; пароль администратора нигде не хранится. Повторный запуск роль не дублирует, другие роли не меняются. Если аккаунт не найден, приложение запускается и пишет предупреждение в лог. Порядок описан в README.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/admin/users` | Только ADMIN; q (имя, контакт или ID), role (CLIENT или DRIVER), page, size | 200 страница AdminUserSummaryResponse | 401 authentication_required; 403 forbidden; 400 invalid_request |
| GET `/api/admin/users/{id}` | Только ADMIN | 200 AdminUserResponse | 401 authentication_required; 403 forbidden; 404 not_found; 400 invalid_request |
| GET `/admin.html`, `/admin-user.html` | Только ADMIN | Страница раздела | Без входа - переадресация на `/auth.html?mode=login&next=…`; без роли ADMIN - переадресация на главную |

Проверка роли выполняется в SecurityConfig для страниц и для всех адресов `/api/admin/**`. Ссылка на раздел в меню показывается только администратору, но доступ определяется сервером, а не скрытием ссылки.

Поиск `q` необязателен, обрезается по краям, длина до 100 символов (иначе 400 invalid_request). Пустой `q` возвращает всех пользователей. Совпадение ищется без учёта регистра как подстрока в имени или email; для телефона из `q` берутся только цифры, и если они есть, ищется подстрока в номере (`700 12` находит `+996700123456`). Символы `%` и `_` в запросе ищутся буквально. Сортировка: createdAt DESC, id DESC. Пагинация и формат страницы - по разделу 1.

AdminUserSummaryResponse:

```json
{
  "id": "6f1c2a3b-4d5e-4f60-8a7b-9c0d1e2f3a4b",
  "name": "Водитель 1",
  "email": "driver1@demo.test",
  "phone": "+996700000001",
  "roles": ["CLIENT", "DRIVER"],
  "hasVehicle": true,
  "createdAt": "2026-10-20T10:15:00+06:00"
}
```

AdminUserResponse содержит `id`, `name`, `email`, `phone` (строка или null), `roles`, `language` (`ru`, `ky` или `en`), `createdAt`, `updatedAt` и `vehicle` - VehicleResponse из раздела 5 (тип, марка, модель, госномер, цвет, пассажирские места, грузоподъёмность, тип кузова) или null, если автомобиля нет. Отсутствие автомобиля - обычный ответ 200 с `vehicle: null`, а не ошибка.

В ответах нет хеша пароля, идентификаторов сессии, CSRF-токенов и других служебных данных. Оба адреса только читают данные: записи пользователя и автомобиля не изменяются, `updatedAt` остаётся прежним.

## 22. Уведомления о предложениях по грузовым заявкам, этап 1 (#73)

Пользователь узнаёт о новых предложениях и о выборе перевозчика по грузовой заявке, не проверяя её вручную (ТЗ, раздел 19). Этап 1 охватывает только предложения по грузовым заявкам (раздел 7). События модерации добавлены в тот же механизм и описаны в разделе 23. Уведомления по другим видам перевозок, отмены и завершения заказов, подбор заявок, email, Telegram и push выполняются отдельно.

События и получатели:

| Тип | Когда создаётся | Получатель | Ссылка |
| --- | --- | --- | --- |
| `CARGO_OFFER_RECEIVED` | Водитель успешно отправил предложение цены (`POST /api/cargo-requests/{id}/offers`, 201) | Автор грузовой заявки | `/details.html?type=cargo&id={cargoRequestId}` |
| `CARGO_OFFER_ACCEPTED` | Автор выбрал предложение (`POST /api/cargo-offers/{id}/accept`, переход PENDING → ACCEPTED) | Водитель выбранного предложения | `/details.html?type=cargo&id={cargoRequestId}` |
| `CARGO_OFFER_NOT_SELECTED` | Тот же выбор перевёл другое ожидающее предложение в NOT_SELECTED | Водитель каждого такого предложения | `/details.html?type=cargo&id={cargoRequestId}` |

Уведомление создаётся в той же транзакции, что и действие, и только после его успешного выполнения. Ошибка действия (400, 403, 404, 409) уведомление не создаёт. Повторное принятие уже принятого предложения возвращает его без изменений и не создаёт новых уведомлений. Предложения, закрытые по истечении срока заявки, отозванные и закрытые при отмене заявки, уведомлений этапа 1 не создают. Дубли дополнительно исключены ограничением уникальности (получатель, тип, предложение) в таблице `notifications`. Миграция `019-notifications` создаёт таблицу; при удалении пользователя, заявки или предложения связанные уведомления удаляются вместе с ними.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/notifications` | Вошедший; page, size | 200 страница NotificationResponse своих уведомлений | 401 authentication_required; 400 invalid_request |
| GET `/api/notifications/unread-count` | Вошедший | 200 `{"count": 2}` | 401 authentication_required |
| POST `/api/notifications/{id}/read` | Только получатель; без тела, CSRF | 200 NotificationResponse с `read=true` | 401 authentication_required; 404 not_found; 400 invalid_request |

Список содержит только уведомления текущего пользователя, сортировка createdAt DESC, id DESC - новые сначала. Получение списка не меняет состояние прочтения. Отметка о прочтении выполняется для одного уведомления: первая отметка задаёт `readAt`, повторная возвращает запись без изменений, поэтому счётчик уменьшается один раз. Чужое или несуществующее уведомление - 404 not_found без данных записи. Уведомления и время прочтения хранятся в базе и сохраняются после выхода из аккаунта и перезапуска приложения.

NotificationResponse:

```json
{
  "id": "2b7f0c1a-9d3e-4f51-8a62-7c1d0e9f3b44",
  "type": "CARGO_OFFER_RECEIVED",
  "read": false,
  "readAt": null,
  "createdAt": "2026-10-29T18:20:00+06:00",
  "cargoRequestId": "5a1e2d3c-4b5a-4c6d-8e7f-9a0b1c2d3e4f",
  "cargoOfferId": "7c8d9e0f-1a2b-4c3d-8e4f-5a6b7c8d9e0f",
  "cargoType": "Мебель",
  "from": "Бишкек",
  "to": "Токмок",
  "price": "2800.00",
  "driverName": "Водитель 2",
  "link": "/details.html?type=cargo&id=5a1e2d3c-4b5a-4c6d-8e7f-9a0b1c2d3e4f"
}
```

`from` и `to` - названия населённых пунктов заявки (localityName, если его нет - label), `price` - цена предложения строкой с 2 знаками, `driverName` - имя водителя предложения. Текст уведомления формирует интерфейс по `type` на RU или KY. Телефоны и контакты в уведомления не входят: переход по ссылке открывает подробности заявки с её текущим состоянием и обычными правами доступа.

Интерфейс: у вошедшего пользователя в шапке есть значок уведомлений со счётчиком непрочитанных. Счётчик обновляется запросом `unread-count` каждые 30 секунд и при возвращении на вкладку, список загружается при открытии. Открытие списка не отмечает уведомления прочитанными. Нажатие на уведомление отмечает его прочитанным и открывает ссылку.

## 23. Модерация: ограничения, объявления, заказы и журнал (#86)

Второй этап админ-панели продолжает раздел 21. Администратор работает через отдельную учётку с ролью `ADMIN` и обычный вход. Все адреса `/api/admin/**` доступны только роли ADMIN: гость получает `401 authentication_required`, обычный пользователь - `403 forbidden`. Проверки роли и ограничений выполняются на сервере. Изменяющие запросы требуют CSRF, ошибки и страницы - по разделам 1 и 9. Эти адреса подключены к разделам React на `admin.html`: пользователи, объявления, заказы и журнал.

Администратор не выполняет действия клиента или водителя: создание публикаций, заявок, предложений и их принятие с аккаунта ADMIN возвращают `403 forbidden`. Чужие профили, цены, маршруты и условия администратор не редактирует, перевозки принудительно не завершает. Ограничить аккаунт другого администратора нельзя: `409 cannot_restrict_admin`.

### Ограничения пользователей

| Тип | Действие |
| --- | --- |
| `ACTIONS` | Запрет новых действий. Пользователь входит в аккаунт, видит причину и работает с уже принятыми заказами по обычным правилам |
| `LOGIN` | Полная блокировка входа. Открытые сессии сразу перестают работать, новый вход отклоняется |

У ограничения обязательна причина и указан срок `endsAt` либо отметка `permanent=true` («Бессрочно»). Временное ограничение перестаёт действовать автоматически в момент `endsAt`: доступ и видимость объявлений проверяются по текущему времени при каждом запросе, фоновое задание не нужно. Ручное снятие требует пояснения.

Статусы ограничения: `ACTIVE` - действует; `EXPIRED` - истёк срок; `LIFTED` - снято администратором.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/admin/users/{id}/restrictions` | ADMIN | 200 `{"active":[AdminRestrictionResponse],"history":[AdminRestrictionResponse]}` | 404 not_found |
| POST `/api/admin/users/{id}/restrictions` | ADMIN; RestrictionCreateRequest | 201 AdminRestrictionResponse | 400 validation_failed; 404 not_found; 409 restriction_already_active/cannot_restrict_admin |
| POST `/api/admin/restrictions/{id}/lift` | ADMIN; `{"reason":"..."}` | 200 AdminRestrictionResponse со статусом LIFTED | 400 validation_failed; 404 not_found; 409 restriction_not_active |

RestrictionCreateRequest:

| Поле | Правило |
| --- | --- |
| `type` | Обязательно: ACTIONS или LOGIN. Неизвестное значение - 400 invalid_request |
| `reason` | Обязательно, 1-1000 символов после обрезки пробелов |
| `permanent` | true - бессрочно, `endsAt` тогда не передаётся (иначе `endsAt: invalid`) |
| `endsAt` | Обязательно при `permanent=false` (`required`); ISO 8601 со смещением +06:00 (`invalid`), позже текущего времени (`must_be_future`) |

Пример: `{"type":"ACTIONS","reason":"Жалобы клиентов","permanent":false,"endsAt":"2026-11-10T18:00:00+06:00"}`.

AdminRestrictionResponse: `id`, `userId`, `type`, `status`, `reason`, `permanent`, `endsAt` (null для бессрочного), `createdAt`, `createdBy` (id/name администратора), `liftedAt`, `liftedBy`, `liftReason`. `history` содержит все ограничения пользователя, новые сначала; `active` - только действующие.

У пользователя одновременно может быть одно действующее ограничение каждого типа. Повторное создание того же типа - `409 restriction_already_active`, новая запись не появляется. Повторное снятие уже снятого ограничения возвращает его без изменений и не создаёт записи в журнале и уведомления. Истёкшее ограничение снять нельзя: `409 restriction_not_active`. Создание и снятие блокируют строку пользователя или ограничения, поэтому параллельные запросы не создают дублей. В базе это дополнительно закреплено частичным уникальным индексом.

Пользователь видит своё ограничение в `GET /api/account`, поле `restriction`: `{"type":"ACTIONS","reason":"Жалобы клиентов","permanent":false,"endsAt":"2026-11-10T18:00:00+06:00","createdAt":"..."}` или null. Если действуют оба типа, показывается LOGIN.

### Что запрещено при ограничении

При действующем ограничении любого типа пользователь получает `403 account_restricted` с полем `restriction` (та же форма, что в AccountResponse) на действиях:

- создание поездки, грузовой заявки, заявки на перевозку животных, заявки на посылку, заявки «Мне нужно ехать», объявления свободного транспорта;
- отправка заявки пассажира, запроса на посылку, предложения по грузу, посылке и заявке «Мне нужно ехать», запроса на свободный транспорт, предложение цены за посылку;
- заключение договорённости: подтверждение пассажира, принятие цены посылки, принятие предложений по грузу, посылке и заявке «Мне нужно ехать», принятие запроса на свободный транспорт.

Второй участник тоже не может заключить новую договорённость с ограниченным пользователем, в том числе принять его ранее отправленное предложение или подтвердить его ранее отправленную заявку: `409 counterparty_unavailable`. Действия над объявлением ограниченного автора по прямой ссылке (новая заявка, предложение, запрос) возвращают `409 publication_closed`.

Разрешено: вход (для ACTIONS), чтение, отмена и отклонение, отзыв своих предложений, завершение принятых заказов, контакты и отзывы по принятым и завершённым заказам, изменение профиля. Ограничение само по себе не отменяет принятые заказы.

Пример ошибки:

```json
{"status":403,"code":"account_restricted","fieldErrors":{},"restriction":{"type":"ACTIONS","reason":"Жалобы клиентов","permanent":false,"endsAt":"2026-11-10T18:00:00+06:00","createdAt":"2026-11-01T12:00:00+06:00"}}
```

### Полная блокировка входа

При создании ограничения LOGIN увеличивается `session_version` пользователя, поэтому все его открытые сессии завершаются (раздел 19): следующий запрос получает `401 authentication_required`. Вход с верным паролем возвращает `403 account_blocked` с полем `restriction`, сессия не создаётся. Неверный пароль по-прежнему даёт `401 invalid_credentials`, поэтому причина блокировки раскрывается только владельцу пароля. После снятия или истечения блокировки вход работает обычным образом.

### Видимость объявлений

Открытые объявления пользователя с действующим ограничением любого типа скрываются из поиска поездок, грузовых заявок и заявок на животных, заявок на посылку, заявок «Мне нужно ехать», свободного транспорта, подбора заказов для поездки (раздел 18) и списка объявлений в публичном профиле. Записи не меняются: после снятия или истечения ограничения в поиск возвращаются только актуальные объявления - открытые и не просроченные. Объявления, отдельно снятые модератором, не возвращаются. По прямой ссылке подробности остаются доступными.

### Объявления

Типы объявлений `ListingType`: `TRIP` (поездка), `CARGO` (грузовая заявка), `ANIMALS` (заявка на перевозку животных), `PARCEL_ORDER` (заявка на посылку), `RIDE_REQUEST` (заявка «Мне нужно ехать»), `FREE_TRANSPORT` (свободный транспорт).

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/admin/listings` | ADMIN; type, authorId, status, removed, q, page, size | 200 страница AdminListingResponse | 400 invalid_request |
| POST `/api/admin/listings/{type}/{id}/remove` | ADMIN; `{"reason":"..."}` | 200 AdminListingResponse | 400 validation_failed/invalid_request; 404 not_found |

Фильтры необязательны и действуют вместе: `type` - ListingType; `authorId` - UUID автора; `status` - статус записи своего типа (например PUBLISHED, OPEN, DRIVER_SELECTED, BOOKED); `removed=true|false` - снятые модератором или нет; `q` - до 100 символов, подстрока без учёта регистра в имени автора и названиях пунктов. Сортировка createdAt DESC, id DESC.

AdminListingResponse: `type`, `id`, `author` (id/name), `status`, `from`, `to` (названия пунктов; для свободного транспорта в районе `from` - район, `to` - null), `departureAt` (для свободного транспорта - начало доступности), `date` (для заявки на посылку), `createdAt`, `active` (открыто и не просрочено), `removed`, `removedAt`, `removalReason`, `authorRestricted`, `visibleInSearch` (active, не снято и автор без ограничения), `link` (страница подробностей).

Снятие объявления:

- причина обязательна; запись и её история сохраняются, статус объявления не меняется;
- объявление исчезает из поиска и подбора, в ответах подробностей `acceptingRequests`, `acceptingOffers` или `active` становятся false, новые заявки и предложения к нему, а также подтверждение ожидающих - `409 publication_closed`;
- ожидающие заявки и предложения закрываются: заявки пассажиров и запросы посылок - CLOSED, предложения по грузу, посылке и заявке «Мне нужно ехать» - NOT_SELECTED, запросы на свободный транспорт - CLOSED;
- принятые заказы сохраняются и продолжаются по обычным правилам;
- автор получает уведомление `LISTING_REMOVED` с причиной;
- повторное снятие возвращает объявление без изменений, не создаёт записи в журнале и уведомления;
- ID другого типа (например заявка на животных с type=CARGO) - 404 not_found.

### Заказы

Типы заказов `OrderType` и что считается заказом:

| Тип | Заказ | ID | Заказчик и водитель | Статус |
| --- | --- | --- | --- | --- |
| `PASSENGER` | Заявка пассажира на поездку | PassengerRequest | пассажир, водитель поездки | статус заявки |
| `PARCEL` | Запрос посылки в поездке | ParcelRequest | отправитель, водитель поездки | статус запроса |
| `CARGO`, `ANIMALS` | Грузовая заявка или заявка на животных с принятым предложением | CargoRequest | автор, водитель принятого предложения | статус заявки |
| `PARCEL_ORDER` | Заявка на посылку с принятым предложением | ParcelOrder | отправитель, водитель принятого предложения | статус заявки |
| `RIDE` | Заявка «Мне нужно ехать» с выбранным водителем | RideRequest | пассажир, выбранный водитель | статус заявки |
| `FREE_TRANSPORT` | Запрос на свободный транспорт | FreeTransportRequest | клиент, водитель объявления | статус запроса |

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/admin/orders` | ADMIN; type, status, participantId, page, size | 200 страница AdminOrderSummaryResponse | 400 invalid_request |
| GET `/api/admin/orders/{type}/{id}` | ADMIN | 200 AdminOrderResponse | 404 not_found |
| POST `/api/admin/orders/{type}/{id}/cancel` | ADMIN; `{"reason":"..."}` | 200 AdminOrderResponse | 400 validation_failed; 404 not_found; 409 invalid_state/participant_not_blocked |
| GET `/api/orders/{type}/{id}/history` | Только участники заказа | 200 OrderHistoryResponse | 401 authentication_required; 404 not_found |

`participantId` находит заказы, где пользователь заказчик или водитель. Сортировка createdAt DESC, id DESC.

AdminOrderSummaryResponse: `type`, `id`, `status`, `customer`, `driver` (id/name), `from`, `to`, `departureAt`, `date`, `price` (строка с 2 знаками или null), `createdAt`, `updatedAt`.

AdminOrderResponse: `type`, `id`, `status`, `createdAt`, `updatedAt`, `conditions`, `participants`, `history`, `adminActions`, `cancellable`, `link`.

- `conditions`: `from`, `to`, `area` (LocationResponse или null), `departureAt`, `date`, `price`, `priceUnit` (для свободного транспорта), `passengers`, `description`, `comment`, `vehicle` (PublicVehicleResponse или null).
- `participants`: два объекта `{role: CUSTOMER|DRIVER, id, name, email, phone, activeRestrictions: [AdminRestrictionResponse]}`.
- `history`: StatusHistoryResponse по порядку времени. Для заказов с предложением в историю входят переходы и заявки, и выбранного предложения.
- `adminActions`: записи журнала по этому заказу.
- `cancellable`: заказ в принятом состоянии, ещё не отменён администратором, и у одного из участников действует блокировка LOGIN.

StatusHistoryResponse: `entity` (PASSENGER_REQUEST, PARCEL_REQUEST, CARGO_REQUEST, CARGO_OFFER, PARCEL_ORDER, PARCEL_OFFER, RIDE_REQUEST, RIDE_OFFER, FREE_TRANSPORT_REQUEST), `entityId`, `status`, `changedAt`, `byAdmin`, `reason` (причина только для изменений администратора, иначе null).

История статусов записывается в базе триггером на каждое создание записи и изменение её статуса, включая массовые закрытия по времени. Для записей, созданных до миграции `021-moderation`, история начинается с текущего статуса на момент `updatedAt`.

Административная отмена:

- доступна только для принятого заказа: CONFIRMED для PASSENGER и PARCEL, DRIVER_SELECTED для CARGO, ANIMALS, PARCEL_ORDER и RIDE, ACCEPTED для FREE_TRANSPORT; иначе `409 invalid_state`;
- хотя бы у одного участника должна действовать блокировка LOGIN; запрет ACTIONS не подходит: `409 participant_not_blocked`;
- причина обязательна;
- изменения повторяют обычную отмену заказа: заявка или запрос получает CANCELLED; у RIDE выбранное предложение тоже получает CANCELLED; у FREE_TRANSPORT объявление получает WITHDRAWN;
- оба участника получают уведомление `ORDER_CANCELLED_BY_ADMIN` с причиной;
- в истории заказа изменение отмечено `byAdmin=true` с причиной;
- повторный запрос возвращает заказ без изменений: второй отмены, записи в журнале и уведомлений не появляется.

OrderHistoryResponse для участника: `type`, `id`, `status`, `cancelledByAdmin`, `cancellationReason`, `history`. Имя и ID администратора участникам не показываются. Посторонний пользователь получает 404.

### Журнал действий администратора

| Метод и адрес | Доступ и запрос | Ответ |
| --- | --- | --- |
| GET `/api/admin/actions` | ADMIN; adminId, action, targetType, targetKind, targetId, userId, page, size | 200 страница AdminActionResponse, новые сначала |

Каждое изменение администратора записывается в таблицу `admin_actions` в той же транзакции, что и само действие. AdminActionResponse: `id`, `admin` (id/name), `action`, `targetType`, `targetKind`, `targetId`, `userId` (кого касается действие), `user` (id/name пользователя из `userId`; `null`, если `userId` пуст или пользователь не найден), `reason`, `changes` (JSON с изменёнными полями), `createdAt`.

| action | targetType / targetKind / targetId | userId | changes |
| --- | --- | --- | --- |
| `RESTRICTION_APPLIED` | RESTRICTION / null / ID ограничения | пользователь | `restrictionId`, `type`, `permanent`, `endsAt` |
| `RESTRICTION_LIFTED` | RESTRICTION / null / ID ограничения | пользователь | `restrictionId`, `type`, `status: {from: ACTIVE, to: LIFTED}` |
| `LISTING_REMOVED` | LISTING / ListingType / ID объявления | автор | `removed: {from: false, to: true}`, `status`, `closedPending` |
| `ORDER_CANCELLED` | ORDER / OrderType / ID заказа | заблокированный участник | `status: {from, to: CANCELLED}`, `blockedUserId` |

Запись создаётся только при фактическом изменении, повтор того же действия её не дублирует. Служба `AdminActionService.record(...)` используется и другими задачами: жалобы (#87) и административный просмотр переписки по жалобе (#89) добавляют свои значения `action` и `targetType`.

### Уведомления модерации

В механизм раздела 22 добавлены типы:

| Тип | Получатель | Ссылка |
| --- | --- | --- |
| `ACCOUNT_RESTRICTED` | Пользователь, которому введено ограничение | `/profile.html` |
| `ACCOUNT_RESTRICTION_LIFTED` | Пользователь после ручного снятия | `/profile.html` |
| `VEHICLE_RESTRICTED` | Владелец автомобиля, которому введено ограничение | `/profile.html#vehicle` |
| `VEHICLE_RESTRICTION_LIFTED` | Владелец автомобиля после снятия ограничения | `/profile.html#vehicle` |
| `LISTING_REMOVED` | Автор снятого объявления | подробности объявления |
| `ORDER_CANCELLED_BY_ADMIN` | Оба участника заказа | подробности объявления, к которому относится заказ |

NotificationResponse дополнен полями `reason`, `restrictionType`, `endsAt` (для ограничений), `targetType` (ListingType или OrderType) и `targetId` (для объявлений и заказов). У уведомлений по грузовым предложениям эти поля null, у уведомлений модерации null - поля груза (`cargoRequestId`, `cargoOfferId`, `cargoType`, `from`, `to`, `price`, `driverName`). Пользователь с блокировкой LOGIN увидит уведомление после окончания блокировки. При автоматическом истечении срока уведомление не создаётся. Дубли исключены ограничением уникальности (получатель, действие администратора).

### Хранение

Миграция `021-moderation`:

- `user_restrictions` - ограничения: тип, причина, срок, кто и когда ввёл, кто, когда и почему снял;
- `admin_actions` - журнал действий администратора;
- `status_history` - история статусов, заполняется триггерами;
- колонки `removed_at`, `removal_reason` в таблицах `trips`, `cargo_requests`, `parcel_orders`, `ride_requests`, `free_transports`;
- новые типы и ссылки в `notifications`.

Все данные сохраняются после перезапуска. Записи физически не удаляются.

### Проверка без интерфейса

Проверки находятся в `ModerationIntegrationTest` и `ModerationScenariosIntegrationTest`: права доступа к `/api/admin/**`, ограничения во всех видах перевозок, принятие ранее отправленных предложений, истечение и ручное снятие, завершение сессий и отказ во входе, снятие объявлений, административная отмена, история, журнал, уведомления и повторные запросы. Вручную: первый администратор назначается по README (раздел 21). Затем выполните вход под ним и вызовите адреса этого раздела с CSRF-токеном из `GET /api/csrf`.

## 16. Заказы на обратный путь

Компонент `frontend/src/publications/RelatedOrders.tsx` показывает заказы водителю завершённой поездки или выбранному водителю завершённой грузовой перевозки. Отдельного API нет.

Он запрашивает первую страницу, до 50 записей каждого типа: `/api/ride-requests`, `/api/parcel-orders` и `/api/cargo-requests`. Начало маршрута совпадает с пунктом назначения завершённой перевозки. Грузовые заявки запрашиваются только для грузового типа транспорта с соответствующим `vehicleType`.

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
| POST `/api/free-transport-requests/{id}/complete` | Водитель; не раньше начала запрошенного дня; сумма берётся из `agreedPrice` (раздел 31) | 200 FreeTransportRequestResponse |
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

## 24. Жалобы по заказам (#87, #100)

Клиент или водитель может пожаловаться на второго участника после выбора перевозчика. Для отменённого заказа учитывается, была ли договорённость до отмены. Поддерживаются `PASSENGER`, `PARCEL`, `CARGO`, `ANIMALS`, `PARCEL_ORDER`, `RIDE` и `FREE_TRANSPORT`. Ограничение новых перевозок `ACTIONS` не мешает подать жалобу по принятому заказу.

| Метод и путь | Действие |
| --- | --- |
| GET `/api/complaints/orders` | Выбрать свой заказ. В истории конкретного заказа доступность подачи обозначает поле `canComplain`. |
| POST `/api/complaints` | Подать жалобу. При успехе возвращает 201 и созданную запись. |
| GET `/api/complaints` | Свои жалобы, начиная с новых. |
| GET `/api/complaints/{id}` | Обращение автора, статус, результат и пояснение. |
| GET `/api/admin/complaints` | Очередь. Поиск `q` по именам участников, тексту или ID жалобы. Необязательные фильтры `status`, `reason` и `date` (YYYY-MM-DD, дата подачи по Бишкеку). |
| GET `/api/admin/complaints/{id}` | Подробности, идентификаторы заказа и обоих участников. |
| POST `/api/admin/complaints/{id}/review` | Взять новую жалобу на рассмотрение. |
| POST `/api/admin/complaints/{id}/close` | Закрыть с результатом и пояснением. |

Списки принимают `page` от 0 и `size` от 1 до 50. По умолчанию возвращаются 20 записей. Для POST требуется CSRF-токен.

При подаче передайте JSON с полями `orderType`, `orderId`, `reason`, `description`. Для заказа используется идентификатор из списка доступных заказов. Причины: `NO_SHOW`, `AGREEMENT`, `PAYMENT`, `BEHAVIOR`, `OTHER`. Описание обязательно, до 1000 символов.

Если есть фото, отправьте тот же запрос как `multipart/form-data`: часть `complaint` содержит JSON с типом `application/json`, в частях `files` передаются изображения. Можно приложить до 6 файлов JPEG, PNG или WebP по 5 МБ. При ошибке вложения жалоба не сохраняется. Список фотографий доступен через `GET /api/photos?ownerType=COMPLAINT&ownerId={id}`. Читать фото могут автор и администратор. Автор может менять вложения, пока жалоба новая.

Статусы: `NEW`, `IN_REVIEW`, `CLOSED`. При закрытии новой или рассматриваемой жалобы передайте `result` (`UPHELD` или `REJECTED`) и непустое `explanation` до 1000 символов. Автор получает уведомление `COMPLAINT_RESOLVED` со ссылкой на решение. В журнале сохраняются действие, администратор и время. Ограничения пользователя, снятие объявления и отмена заказа выполняются отдельно через модерацию.

Ошибки: 400 при неверном типе или незаполненном обязательном поле, 403 при вызове административного API без роли, 404 для недоступного заказа, жалобы или фото. Код 409 `complaint_already_open` означает, что у автора уже есть открытая жалоба на этот заказ. Код `complaint_closed` возвращается при попытке изменить закрытое решение, `complaint_photos_locked` при изменении вложений после начала рассмотрения. Повтор того же решения возвращает 200, сохраняя одну запись о закрытии и одно уведомление.

## 25. Продвижение объявлений (#102)

Владелец открытого объявления выбирает услугу. `BOOST` поднимает объявление в подходящих результатах поиска до разбивки на страницы. Среди поднятых объявлений сохраняется обычная сортировка. `HIGHLIGHT` выделяет карточку цветом, `URGENT` добавляет отметку «Срочно». Услуги можно сочетать.

| Метод и путь | Кто и что делает |
| --- | --- |
| GET `/api/promotions/tariffs` | Любой пользователь смотрит цены. Изначально каждая услуга стоит 50 сом. |
| GET `/api/promotions/active?type=TRIP&ids=id1,id2` | Активные эффекты и срок для списка до 50 объявлений одного типа. |
| GET `/api/promotions/listings/{type}/{id}` | Владелец смотрит историю и доступность услуг. |
| POST `/api/promotions/listings/{type}/{id}` | Владелец передаёт `kind` и показанную в интерфейсе цену `expectedPrice`. Ответ 201. |
| POST `/api/promotions/{id}/payments` | Владелец передаёт `requestId`, `method` (`DIRECT_DEMO` / `BALANCE`) и `outcome` (`SUCCESS` / `FAILED`). Успех сразу активирует услугу. |
| POST `/api/promotions/payments` | Несколько услуг одного объявления: `items` с отдельными `promotionId`/`requestId`, общие `method` и `outcome`. Оплата всего нового набора атомарна. |
| POST `/api/promotions/{id}/demo-payment` | Совместимый путь с тем же обязательным телом, без этапа ручной активации. |
| GET `/api/promotions/{id}` | Владелец смотрит запись, в том числе после прекращения услуги. Чужая запись — 404. |
| GET `/api/promotions/{id}/payments?page=0&size=20` | Владелец смотрит платежи и неуспешные попытки, от новых к старым. |
| GET `/api/admin/promotions?kind=BOOST&status=ACTIVE&page=0&size=20` | Администратор фильтрует историю по услуге и состоянию. |
| GET `/api/admin/promotions/{id}` | Администратор открывает запись независимо от страницы списка. |
| GET `/api/admin/promotions/{id}/payments?page=0&size=20` | Административная история попыток оплаты. |
| PUT `/api/admin/promotions/tariffs/{kind}` | Администратор задаёт `price`. Новая цена действует только для новых заявок, изменение записывается в административный журнал. |
| POST `/api/admin/promotions/{id}/disable` | Обязательное тело `{"reason":"Причина отключения"}`, 1–1000 символов после проверки непустого значения. |

Ручной endpoint `/api/admin/promotions/{id}/activate` удалён. Состояния: `AWAITING_PAYMENT`, `ACTIVE`, `EXPIRED`, `DISABLED`. Неуспешный результат оплаты хранится в `promotion_payments`, не переводит услугу в отдельное состояние и не включает эффект.

Типы объявлений: `TRIP`, `CARGO`, `ANIMALS`, `PARCEL_ORDER`, `RIDE_REQUEST`, `FREE_TRANSPORT`.

### Оплата нескольких услуг одним подтверждением

`POST /api/promotions/payments` принимает от одной до трёх разных заявок разных услуг одного собственного объявления:

```json
{
  "items": [
    {"promotionId":"c5c8bfa6-a099-4a57-8eef-bdaac5a33d40","requestId":"1aaac29f-8152-4ae8-a4cb-84991fd17196"},
    {"promotionId":"ea68f98b-cd0a-4b25-a3ca-1f0c28b00b0e","requestId":"9b5f9570-1f45-46a1-8fa7-b9704b9d3e18"}
  ],
  "method":"BALANCE",
  "outcome":"SUCCESS"
}
```

Ответ 200 — массив `PromotionPaymentResponse`, упорядоченный по ID заявок. На каждую услугу сохраняются свои платёж, ключ повтора, операция баланса и срок. Сумма берётся из заблокированных заявок; цена и владелец в запросе не передаются. Для списания всего нового набора проверяется общий остаток под блокировкой. Списание и активации выполняются одной транзакцией: ошибка любой услуги откатывает весь новый набор.

При недостатке общей суммы возвращается 409 `promotion_insufficient_balance`, сохраняются отдельные неуспешные попытки, списаний и активных эффектов нет. Идентичный повтор сохраняет первоначальный отказ даже после пополнения; для новой попытки нужны новые ключи. При прямом `FAILED` возвращается массив неуспешных попыток без активации.

Ключ принадлежит отдельной услуге. Идентичные повторы возвращают исходные периоды и остатки; смена заявки, метода или результата при том же ключе даёт 409 `request_id_reused`. Смешивание новых и уже использованных ключей также даёт 409. Перестановка элементов не меняет результат. Повторные ID заявок/ключей — 400 `invalid_request`; разные объявления или повтор одной услуги в новом наборе — также 400 `invalid_request`; отсутствие полей/пустой или слишком большой список — 400 `validation_failed`. Права владельца и роль DRIVER для баланса проверяются сервером.

Клиент сохраняет до результата только список ID заявок/ключей и общий способ/результат, блокирует изменение состава во время повтора. Реквизиты карты в API и хранилище не попадают.

Одиночная оплата по прежнему адресу сохраняется. Полный отчёт: [promotion-multiple-services.md](promotion-multiple-services.md).


Пример оплаты:

```json
{"requestId":"c5c8bfa6-a099-4a57-8eef-bdaac5a33d40","method":"BALANCE","outcome":"SUCCESS"}
```

Ответ `PromotionPaymentResponse`: `id`, `promotionId`, `ownerId`, `requestId`, `method`, `outcome`, `amount`, `createdAt`, `paidAt`, `startsAt`, `endsAt`, `balanceOperationId`, `balanceAfter`, `requestedOutcome`, `failureCode`, `legacy`. Для прямой оплаты поля операции и остатка — `null`. При `FAILED` оплата и период не устанавливаются; повтор с новым результатом требует нового `requestId`. У балансовой оплаты допустим только `SUCCESS`; ошибка проверки средств возвращается отдельно.

Одна успешная оплата на заявку защищена блокировками и уникальным индексом. Порядок блокировок: ключ запроса → объявление → заявка → баланс. Списание, операция `SERVICE_PAYMENT`, запись успешного платежа и активация входят в одну транзакцию. Идентичный повтор возвращает сохранённый ответ с исходными датами и остатком, даже после закрытия объявления. Повтор того же ключа с другим владельцем, ID заявки, способом или результатом — 409 `request_id_reused`. Другой ключ у оплаченной заявки — 409 `promotion_already_paid`. Недостаток средств — 409 `promotion_insufficient_balance`, без списания. Такой отказ фиксируется отдельной попыткой с `outcome=FAILED`, исходным `requestedOutcome=SUCCESS` и `failureCode`; HTTP-ошибка формируется после сохранения попытки. Повтор того же ключа сохраняет отказ даже после пополнения. Для новой попытки интерфейс создаёт новый ключ.

Роль `DRIVER` нужна только для `BALANCE`, независимо от текущего режима интерфейса и вида собственного объявления. Прямая оплата доступна всем владельцам и не меняет баланс. Клиенту без `DRIVER` баланс не создаётся. В журнале баланса операция содержит `requestId`, `promotionId`, `serviceKind`, `listingType`, `listingId`; у сервисного списания сумма отрицательна, остаток неотрицателен. Поля заказа и комиссии не подменяются данными продвижения.

В `PromotionResponse` добавлены `ownerId`, `activationSource` (`SYSTEM` / `ADMIN` для старой истории), `terminatedAt`, `terminationReason`, `paymentId`, `paymentMethod`, `balanceOperationId`. Системной активации соответствует `activatedBy=null`. Исходный период сохраняется; фактическое прекращение хранится отдельно. Причины системы: `TIME_EXPIRED`, `LISTING_EXPIRED`, `LISTING_CLOSED`, `ADMIN_REMOVED`, `LEGACY_DISABLED`, `LEGACY_UNAVAILABLE`; при ручном отключении хранится введённая причина.

Период равен 24 часам от серверного `clock_timestamp()`. Фактический эффект заканчивается раньше при закрытии/снятии/истечении объявления. Это учитывается в SQL до пагинации, через прежний `listing_is_boosted`; исходные фильтры и порядок внутри поднятых результатов не меняются. Триггеры прекращают услуги при изменении объявления; повторное открытие или перенос уже истёкшего объявления не восстанавливает услугу. Истечение по времени учитывается запросами немедленно; фоновая сверка раз в 30 секунд сохраняет точное время окончания в истории. В API активных эффектов `endsAt` ограничен сроком объявления. Автоматического возврата или перерасчёта нет.

Миграция `034-automatic-promotion-payments.sql` сохраняет старые активные периоды и создаёт записи старых демонстрационных платежей с `legacy=true`, без списаний. Старые оплаченные ожидающие заявки на доступные объявления активируются системой на 24 часа с момента миграции; недоступные отключаются с причиной. Неоплаченные заявки остаются неоплаченными. Исходные миграции не редактируются.

Форма прямой оплаты содержит ручной ввод номера карты, имени, срока и CVC/CVV. Кнопка автозаполнения, выбор результата и сообщения о демонстрационном режиме удалены из интерфейса. Локальная проверка требует 16 цифр номера, непустое имя, действующий месяц в формате ММ/ГГ и три цифры CVC/CVV. Новая попытка отправляет `outcome=SUCCESS`; интерфейс показывает фактический результат из ответа сервера. Ранее сохранённый незавершённый запрос повторяется без изменения параметров. Реквизиты не отправляются в API и не записываются в БД/журналы. Клиент сохраняет в `sessionStorage` только ключ и параметры незавершённого запроса. Серверный режим остаётся демонстрационным; поступления по нему не включаются в статистику реальных доходов (её прежний расчёт по `COMMISSION` не изменён). Для проверки отказа через API по-прежнему доступен `outcome=FAILED`.

Пагинация историй: `page>=0`, `size=1..50`; стабильная сортировка по дате и ID от новых к старым. Административные изменения добавляют события `PROMOTION_TARIFF_CHANGED` и `PROMOTION_DISABLED` с автором и причиной/составом изменения.

Подробнее о проверках и демонстрации: [promotion-payments.md](promotion-payments.md).

## 26. Уведомления по перевозкам, этап 2 (#88)

Это дополнение к разделу 22. Механизм хранения, GET `/api/notifications`, GET `/api/notifications/unread-count` и POST `/api/notifications/{id}/read` не изменён. Уведомления создаются в одной транзакции с изменением заказа. Для всех новых событий используется `eventKey` - уникальный ключ из получателя, типа события, вида записи и ID записи. Повторная команда не создаёт второй записи; существующие события `CARGO_OFFER_*` по-прежнему пишутся старым способом и не дублируются.

Новые уведомления используют **тип события**, **тип объекта** (`targetType`), **ID объекта** (`targetId`), `link` и необязательный `reason` - машинный код причины. Поля с контактами, телефоном или персональными заметками из заявок не передаются. Старые поля `cargoRequestId`, `cargoOfferId`, `price` и т. д. в новых событиях имеют `null`. `read` и `readAt` по-прежнему принадлежат только владельцу уведомления.

| Событие | Когда | Получатель | Объекты |
| --- | --- | --- | --- |
| `REQUEST_RECEIVED` | Новая пассажирская заявка, посылка в поездке либо запрос на свободный транспорт | Водитель объявления | `PASSENGER_REQUEST`, `PARCEL_REQUEST`, `FREE_TRANSPORT_REQUEST` |
| `PRICE_OFFERED` | Водитель предложил цену на посылку в поездке | Отправитель посылки | `PARCEL_REQUEST` |
| `REQUEST_ACCEPTED` | Подтверждение пассажира / цены посылки / запроса свободного транспорта | Автор заявки или водитель, предложивший цену (посылка) | Соответствующий тип запроса |
| `REQUEST_REJECTED` | Отклонение пассажира, посылки либо свободного транспорта | Противоположная сторона | Соответствующий тип запроса |
| `OFFER_RECEIVED` | Новое предложение на самостоятельный пассажирский заказ либо самостоятельную посылку | Автор объявления | `RIDE_OFFER`, `PARCEL_OFFER` |
| `OFFER_ACCEPTED` | Автор выбрал исполнителя | Выбранный водитель | `RIDE_OFFER`, `PARCEL_OFFER` |
| `OFFER_NOT_SELECTED` | Выбран другой исполнитель; публикация закрыта; срок истёк | Водитель ожидающего предложения | `RIDE_OFFER`, `PARCEL_OFFER`, `CARGO_OFFER` |
| `OFFER_REJECTED` | Автор заявки отклонил предложение | Водитель отклонённого предложения | `RIDE_OFFER`, `PARCEL_OFFER`, `CARGO_OFFER` |
| `ORDER_CANCELLED` | Отмена уже принятого заказа | Второй участник | `PASSENGER_REQUEST`, `PARCEL_REQUEST`, `FREE_TRANSPORT_REQUEST`, `RIDE_OFFER`, `PARCEL_ORDER`, `CARGO_REQUEST` |
| `ORDER_COMPLETED` | Завершение принятого заказа | Второй участник | `PASSENGER_REQUEST`, `PARCEL_REQUEST`, `FREE_TRANSPORT_REQUEST`, `RIDE_REQUEST`, `PARCEL_ORDER`, `CARGO_REQUEST` |
| `REQUEST_CLOSED` | Ожидающий запрос закрыт без принятия | Автор ожидающего запроса | `PASSENGER_REQUEST`, `PARCEL_REQUEST`, `FREE_TRANSPORT_REQUEST` |

**Груз и животные:** действия по новым предложениям и выбору водителя сохраняют события `CARGO_OFFER_RECEIVED`, `CARGO_OFFER_ACCEPTED`, `CARGO_OFFER_NOT_SELECTED` этапа 1. Тип заявки `ANIMALS` передаётся через `cargoType`. Завершение и отмена принятых грузов и животных создают `ORDER_COMPLETED` / `ORDER_CANCELLED`. События о модерации по-прежнему обрабатываются разделом 23.

**Причины:** `expired` - истёк срок; `listing_withdrawn` - публикация закрыта или снята; `other_selected` - выбран другой участник; `publication_closed` - публикация перестала принимать запросы. В случае отмены принятого заказа `reason = null`.

**Локализация:** React получает код события и объекта, а текст формирует по текущему языку интерфейса. Рекомендуемые локализации:

| Код | Русский | Кыргызча |
| --- | --- | --- |
| `REQUEST_RECEIVED` | Новый запрос по объявлению | Жарыя боюнча жаңы суроо-талап |
| `PRICE_OFFERED` | Водитель предложил цену | Айдоочу баа сунуштады |
| `REQUEST_ACCEPTED` | Ваш запрос принят | Суроо-талабыңыз кабыл алынды |
| `REQUEST_REJECTED` | Ваш запрос отклонён | Суроо-талабыңыз четке кагылды |
| `OFFER_RECEIVED` | Получено новое предложение | Жаңы сунуш түштү |
| `OFFER_ACCEPTED` | Ваше предложение принято | Сунушуңуз кабыл алынды |
| `OFFER_NOT_SELECTED` | Предложение закрыто | Сунуш жабылды |
| `OFFER_REJECTED` | Ваше предложение отклонено | Сунушуңуз четке кагылды |
| `ORDER_CANCELLED` | Заказ отменён | Буйрутма жокко чыгарылды |
| `ORDER_COMPLETED` | Заказ завершён | Буйрутма аяктады |
| `REQUEST_CLOSED` | Запрос закрыт | Суроо-талап жабылды |
| `expired` | Истёк срок | Мөөнөтү бүттү |
| `listing_withdrawn` | Объявление снято | Жарыя алынып салынды |
| `other_selected` | Выбран другой участник | Башка катышуучу тандалды |
| `publication_closed` | Объявление закрыто | Жарыя жабылды |

**Навигация:** `targetId` идентифицирует сам запрос/предложение; `link` открывает родительскую публикацию: `type=trip`, `type=cargo`, `type=ride`, `type=parcel`, `type=free-transport`. Серверные GET защищены существующими проверками доступа; например, чужие предложения не возвращаются. Для закрытой или завершённой публикации GET возвращает её актуальное состояние, если доступ разрешён; для удалённой/недоступной записи UI обрабатывает обычный 404/403, не раскрывая содержимое.

**Автозакрытие:** фоновый обработчик каждые ~60 секунд просматривает порциями до 100 ожидающих записей каждого вида и закрывает просроченные, сохраняя событие в той же транзакции. Он не требует открытия страницы. Повторное сканирование терминальных статусов не создаёт уведомлений. Новые уведомления имеют уникальный `event_key` в БД. SMS, email, push и React-экран в этот этап не входят.

Пример нового уведомления:

```json
{
  "id":"2b7f0c1a-9d3e-4f51-8a62-7c1d0e9f3b44",
  "type":"REQUEST_CLOSED", "read":false, "readAt":null,
  "createdAt":"2026-11-04T18:00:00+06:00",
  "cargoRequestId":null, "cargoOfferId":null, "price":null,
  "reason":"expired", "targetType":"FREE_TRANSPORT_REQUEST",
  "targetId":"5a1e2d3c-4b5a-4c6d-8e7f-9a0b1c2d3e4f",
  "link":"/details.html?type=free-transport&id=7c8d9e0f-1a2b-4c3d-8e4f-5a6b7c8d9e0f"
}
```

## 27. Настраиваемые комиссии (#101)

Комиссии хранятся в `commission_settings` (миграция `024-commission-settings`), и меняются без правки кода. Они **только рассчитываются**, списаний денег, штрафов, платёжного шлюза и изменения баланса водителя в этом модуле нет. Процент от суммы применяется один раз с округлением до сотых (HALF_UP).

Настройки имеют три `scope`: `VEHICLE` - один `vehicleType` из справочника `VEHICLE_TYPE` (неизвестный код - `vehicleType: invalid`); `SERVICE` - либо один `serviceType` из `OrderType` (`PASSENGER`, `PARCEL`, `CARGO`, `ANIMALS`, `PARCEL_ORDER`, `RIDE`, `FREE_TRANSPORT`), либо одна `serviceCategory` из справочника `SERVICE_CATEGORY` (неизвестный код - `serviceCategory: invalid`), но не оба сразу; `GENERAL` - без обоих типов. Указывать два типа одновременно либо тип не соответствующий уровню нельзя. На каждый ключ существует максимум одна запись. `enabled=true` требует `percent` от `0` до `100` с максимум двумя знаками после точки. `0%` считается **заданной комиссией**. Для `enabled=false` следует передать `percent: null`: отключённый уровень останавливает поиск и даёт комиссию 0. **Отсутствующая строка** в таблице означает переход к более общему уровню.

Правило поиска: VEHICLE → SERVICE по категории услуги заказа (только грузовые заявки и перевозка животных с категорией) → SERVICE по виду перевозки → GENERAL → комиссия отсутствует (0). Проценты не суммируются; результат не кэшируется, каждый новый расчёт читает актуальные настройки из БД.

| Метод | Доступ | Назначение |
| --- | --- | --- |
| GET `/api/admin/commissions` | ADMIN | Список сохранённых настроек, включая отключённые |
| PUT `/api/admin/commissions` | ADMIN + CSRF | Создать или заменить по ключу `(scope, serviceType, vehicleType)` |
| GET `/api/admin/commissions/calculate?serviceType=CARGO&vehicleType=PORTER&serviceCategory=MOVING&amount=1000.00` | ADMIN | Расчёт без изменения БД; `serviceCategory` необязателен |

Запрос на создание/изменение:

```json
{"scope":"VEHICLE","vehicleType":"PORTER","serviceType":null,"enabled":true,"percent":5.00}
```

Для `GENERAL` оба типа должны быть null; для `SERVICE` необходим `serviceType`, а `vehicleType` null; для `VEHICLE` наоборот. Ответ `CommissionSettingResponse`: `id`, `scope`, `serviceType`, `serviceCategory`, `vehicleType`, `enabled`, `percent`, `updatedBy` (UUID администратора), `updatedAt` (ISO 8601). Обновление сохраняет прежний `id`, нового значения достаточно для изменения без перезапуска сервера.

Пример расчёта:

```json
{
  "serviceType":"CARGO", "vehicleType":"PORTER", "amount":1000.00,
  "percent":5.00, "commission":50.00, "appliedScope":"VEHICLE", "enabled":true
}
```

Если настроек нет, `appliedScope: null`, `enabled: false`, `percent: 0`, `commission: 0`. Отключённая настройка возвращает свой `appliedScope`, но `enabled: false` и комиссию 0. Неверные сочетания полей, проценты и суммы: 400 `validation_failed` с указанием поля; без входа 401, без ADMIN 403. Изменение требует CSRF. Расчёт предназначен для серверной финансовой логики и административной диагностики; автоматическое использование в денежных операциях отдельно согласовывается с заказчиком.

DELETE `/api/admin/commissions/{id}` удаляет настройку и возвращает 204. После удаления снова действует наследование от следующего уровня. Требуются ADMIN и CSRF. Уже рассчитанные финансовые операции не меняются.

## 28. Справочники и модерация отзывов (#99)

Продолжение административного раздела (21, 23). Все адреса `/api/admin/**` доступны только роли ADMIN: гость получает `401 authentication_required`, обычный пользователь - `403 forbidden`. Изменяющие запросы требуют CSRF. Каждое изменение записывается в журнал действий (раздел 23) в той же транзакции. React-экраны подключаются в #90.

### Справочники

Справочные значения хранятся в таблице `catalog_items` (миграция `024-catalog-review-moderation`). Виды справочников `CatalogKind`:

| kind | Что содержит | Изменение |
| --- | --- | --- |
| `SERVICE_TYPE` | Типы перевозок: TRIP, CARGO, ANIMALS, PARCEL_ORDER, RIDE_REQUEST, FREE_TRANSPORT | Только просмотр |
| `SERVICE_CATEGORY` | Категории услуг внутри грузовых заявок и перевозки животных: MOVING (Переезд), COMMERCIAL_CARGO (Коммерческий груз) | Создание, изменение, отключение, удаление неиспользуемых |
| `VEHICLE_TYPE` | Типы транспорта: CAR, MINIVAN, TAXI, MINIBUS, BUS (пассажирские); PORTER, GAZELLE, TRUCK, VAN, SEMI_TRUCK, TOW_TRUCK, SPECIAL_EQUIPMENT, OTHER (грузовые) | Создание, изменение, отключение, удаление неиспользуемых |
| `BODY_TYPE` | Типы кузова: OPEN, CLOSED, TENT, REFRIGERATED, OTHER | Только просмотр |
| `PARCEL_CATEGORY` | Категории заявок на посылку | Создание, изменение, отключение, удаление неиспользуемых |
| `ANIMAL_TYPE` | Виды животных в заявках на перевозку животных | Создание, изменение, отключение, удаление неиспользуемых |

Типы перевозок и кузова связаны со сценариями и проверками сервера, поэтому администратор их только просматривает: любая попытка изменить - `409 catalog_read_only`.

У `VEHICLE_TYPE` и `SERVICE_CATEGORY` есть применимость `appliesTo` (миграция `044-service-vehicle-catalogs`):

| kind | Значения `appliesTo` | Где используется |
| --- | --- | --- |
| `VEHICLE_TYPE` | `PASSENGER`, `CARGO` | `PASSENGER`: желаемый транспорт в заявке «Мне нужно ехать», фильтр поиска поездок и заявок пассажиров. `CARGO`: обязательный тип в грузовой заявке и заявке на перевозку животных и их фильтры. Добавление автомобиля, желаемый транспорт посылки, свободный транспорт и комиссии принимают любой активный тип |
| `SERVICE_CATEGORY` | `CARGO`, `ANIMALS` | Необязательная категория в грузовой заявке (`CARGO`) или заявке на перевозку животных (`ANIMALS`), карточка, подробности и фильтр `serviceCategory` |

Тип, применимый только к `CARGO`, считается грузовым: при добавлении автомобиля нужны грузоподъёмность и тип кузова, а в поездку такой автомобиль берёт не больше одного пассажира. Применимость можно изменить, пока значение нигде не используется, иначе `409 catalog_applicability_locked`.

Значения, которые были в системе до миграции, отмечены `system=true`: их можно переименовать и отключить, но нельзя удалить (`409 catalog_item_system`). Код значения после создания не меняется.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/catalog?kind=PARCEL_CATEGORY` | Все; `kind` обязателен | 200 массив CatalogItemResponse, только активные | 400 invalid_request |
| GET `/api/catalog?kind=PARCEL_CATEGORY&includeInactive=true` | Все; `kind` обязателен | Названия активных и отключённых значений для ранее созданных заявок; без данных администратора | 400 invalid_request |
| GET `/api/admin/catalog` | ADMIN; необязательный `kind` | 200 массив AdminCatalogItemResponse | 400 invalid_request |
| POST `/api/admin/catalog` | ADMIN; CatalogItemCreateRequest | 201 AdminCatalogItemResponse | 400 validation_failed; 409 catalog_read_only/catalog_code_taken |
| PATCH `/api/admin/catalog/{id}` | ADMIN; CatalogItemUpdateRequest | 200 AdminCatalogItemResponse | 400 validation_failed; 404 not_found; 409 catalog_read_only |
| DELETE `/api/admin/catalog/{id}` | ADMIN | 204 без тела | 404 not_found; 409 catalog_read_only/catalog_item_system/catalog_item_in_use |

CatalogItemCreateRequest:

| Поле | Правило |
| --- | --- |
| `kind` | Обязательно; PARCEL_CATEGORY, ANIMAL_TYPE, SERVICE_CATEGORY или VEHICLE_TYPE, остальные - 409 catalog_read_only |
| `code` | Обязательно; пробелы по краям убираются, буквы переводятся в верхний регистр; латиница, цифры и `_`, начинается с буквы, 2-30 символов (иначе `code: invalid`); уникален внутри вида (иначе 409 catalog_code_taken) |
| `nameRu`, `nameKy` | Обязательно, 1-100 символов после обрезки пробелов |
| `sortOrder` | Необязательно; целое 0-9999, по умолчанию 0 |
| `active` | Необязательно; по умолчанию true |
| `appliesTo` | Для VEHICLE_TYPE и SERVICE_CATEGORY обязательно, хотя бы одно допустимое значение; для остальных видов не передаётся (иначе `appliesTo: invalid`) |

Пример: `{"kind":"PARCEL_CATEGORY","code":"GLASS","nameRu":"Стекло и посуда","nameKy":"Айнек жана идиш","sortOrder":80}`.

CatalogItemUpdateRequest: `nameRu`, `nameKy`, `sortOrder`, `active`, `appliesTo` - все необязательны, переданные поля меняются, остальные сохраняются. Пустое имя - `required`. `active=false` отключает значение. Запрос без фактических изменений возвращает запись и не создаёт записи в журнале.

CatalogItemResponse: `kind`, `code`, `nameRu`, `nameKy`, `sortOrder`, `active`, `appliesTo`. Сортировка sortOrder ASC, code ASC.

AdminCatalogItemResponse: `id`, `kind`, `code`, `nameRu`, `nameKy`, `active`, `system`, `editable` (вид допускает изменение), `sortOrder`, `appliesTo`, `usageCount` (сколько записей используют значение), `deletable` (вид допускает изменение, значение не встроенное и не используется), `createdAt`, `updatedAt`, `updatedBy` (id/name администратора или null).

Правила целостности:

- создание заявки на посылку и заявки на перевозку животных принимает только активный код своего справочника; неизвестный или отключённый код - 400 validation_failed с `category: invalid` или `animalType: invalid`;
- тип транспорта и категория услуги принимаются, только если значение активно и применимо к операции, иначе `vehicleType: invalid`, `type: invalid` или `serviceCategory: invalid`; при изменении заявки или автомобиля уже сохранённое отключённое значение можно оставить;
- отключение не меняет существующие записи: они сохраняют код и показываются как раньше;
- удалить можно только неиспользуемое и не встроенное значение; используемое - `409 catalog_item_in_use`, вместо удаления его отключают;
- в БД колонки `parcel_orders.category`, `cargo_requests.animal_type`, `cargo_requests.service_category` и колонки `vehicle_type` в `vehicles`, `cargo_requests`, `ride_requests`, `parcel_orders`, `commission_settings` связаны с `catalog_items` внешним ключом, поэтому удаление используемого значения невозможно даже при одновременных запросах.

Формы новых заявок берут только активные значения из `GET /api/catalog`. Для названий в существующих заявках интерфейс передаёт `includeInactive=true`, чтобы отключение категории не заменяло её название кодом. В обоих случаях показывается `nameRu` или `nameKy` по языку. Проверка создания на сервере по-прежнему запрещает отключённые значения.

### Модерация отзывов

Отзыв, снятый с публикации, не показывается в `GET /api/users/{id}/reviews` и не учитывается в рейтинге (`rating`, `/api/reviews/ratings`, публичный профиль). Текст, оценка, автор и получатель отзыва не меняются. Автор не может оставить новый отзыв по тому же заказу: правило уникальности сохраняется. Статусы модерации `ReviewStatus`: `PUBLISHED` - опубликован, `HIDDEN` - снят администратором.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/admin/reviews` | ADMIN; authorId, recipientId, rating, status, page, size | 200 страница AdminReviewResponse | 400 invalid_request |
| GET `/api/admin/reviews/{id}` | ADMIN | 200 AdminReviewDetailsResponse | 404 not_found |
| POST `/api/admin/reviews/{id}/hide` | ADMIN; `{"reason":"..."}` | 200 AdminReviewDetailsResponse | 400 validation_failed; 404 not_found |

Фильтры необязательны и действуют вместе: `authorId`, `recipientId` - UUID; `rating` - целое 1-5; `status` - PUBLISHED или HIDDEN. Сортировка createdAt DESC, id DESC, страница по разделу 1.

AdminReviewResponse: `id`, `author` и `recipient` (`id`, `name`, `email`), `rating`, `text`, `createdAt`, `status`, `hiddenAt`, `hiddenBy` (id/name администратора), `hiddenReason`, `orderType` и `orderId` - заказ, к которому относится отзыв (OrderType из раздела 23, для перехода к `/api/admin/orders/{type}/{id}`).

AdminReviewDetailsResponse: `review` (AdminReviewResponse) и `adminActions` - записи журнала по отзыву.

Снятие с публикации:

- причина обязательна, до 1000 символов;
- сохраняются причина, администратор и время;
- автор получает уведомление `REVIEW_HIDDEN` с причиной и ссылкой на профиль получателя (`/user.html?id={recipientId}`), в NotificationResponse `targetType=REVIEW`, `targetId` - ID отзыва;
- повторный запрос возвращает отзыв без изменений, не создаёт записи в журнале и уведомления;
- автоматической модерации нет.

### Журнал

Новые значения `action` в `admin_actions`:

| action | targetType / targetKind / targetId | reason | changes |
| --- | --- | --- | --- |
| `CATALOG_ITEM_CREATED` | CATALOG_ITEM / CatalogKind / ID значения | null | `code`, `nameRu`, `nameKy`, `sortOrder`, `active` |
| `CATALOG_ITEM_UPDATED` | CATALOG_ITEM / CatalogKind / ID значения | null | только изменённые поля в виде `{from, to}` |
| `CATALOG_ITEM_DELETED` | CATALOG_ITEM / CatalogKind / ID значения | null | `code`, `nameRu`, `nameKy` |
| `REVIEW_HIDDEN` | REVIEW / null / ID отзыва | причина | `status: {from: PUBLISHED, to: HIDDEN}`, `recipientId`, `rating`; `userId` - автор отзыва |

Для справочников причина не требуется, для модерации отзывов, ограничений, объявлений и заказов она обязательна. Это закреплено ограничением CHECK в БД.

### Хранение и проверка

Миграция `024-catalog-review-moderation` создаёт `catalog_items` и заполняет её значениями, которые раньше были зашиты в код, добавляет внешние ключи категорий, поля `hidden_at`, `hidden_by_id`, `hidden_reason` в `reviews`, новые действия журнала и тип уведомления. Все данные сохраняются после перезапуска.

Проверки: `AdminCatalogReviewIntegrationTest` - доступ гостя, пользователя и администратора; справочники только для просмотра; создание, изменение, отключение и удаление; запрет удаления используемых и встроенных значений; создание заявки с отключённой категорией; снятие отзыва, повтор, рейтинг, уведомление и журнал.

## 29. Переписка по заказу (#89, #109)

Переписка открывается после принятия запроса или выбора перевозчика и привязана к конкретной договорённости клиента и водителя. Заказ определяется парой `{type}/{orderId}`. Это те же типы и идентификаторы, что в истории заказа (`/api/orders/{type}/{id}/history`) и в разделе администратора:

| `type` | `orderId` | Клиент | Водитель | Переписка открыта при статусе |
| --- | --- | --- | --- | --- |
| `PASSENGER` | id заявки пассажира в поездке | пассажир | водитель поездки | `CONFIRMED` |
| `PARCEL` | id заявки на посылку в поездке | отправитель | водитель поездки | `CONFIRMED` |
| `CARGO` | id грузовой заявки | клиент | владелец машины из принятого предложения | `DRIVER_SELECTED` |
| `ANIMALS` | id заявки на перевозку животных | клиент | владелец машины из принятого предложения | `DRIVER_SELECTED` |
| `PARCEL_ORDER` | id объявления о посылке | отправитель | владелец машины из принятого предложения | `DRIVER_SELECTED` |
| `RIDE` | id заявки «Мне нужно ехать» | пассажир | водитель принятого предложения | `DRIVER_SELECTED` |
| `FREE_TRANSPORT` | id запроса на свободный транспорт | клиент | водитель объявления | `ACCEPTED` |

Если в поездке несколько пассажиров или посылок, у каждой заявки своя переписка с водителем: другие участники поездки её не видят.

### Правила доступа

- Читать и писать могут только клиент и водитель этого заказа. Для остальных, в том числе для пассажиров той же поездки, ответ `404 not_found`, как если бы заказа не было.
- До принятия заказа: `409 chat_not_available` и для чтения, и для отправки, в том числе прямым запросом. Для грузовых заявок, посылок и «Мне нужно ехать», где перевозчик ещё не выбран, участника нет, поэтому ответ `404 not_found`.
- После завершения или отмены история доступна для чтения, отправка закрыта: `409 chat_closed`. Проверка выполняется на сервере в момент отправки, поэтому запрос из уже открытого чата тоже получает отказ.
- Ограничение «Новые действия» (`ACTIONS`) не мешает переписке по действующему заказу. При ограничении входа (`LOGIN`) действуют общие правила: сессия завершается, вход запрещён.
- Администратор не отправляет сообщения от имени участников и не видит переписку через адреса участников.

### Адреса участника

Все адреса требуют сессии; изменяющие запросы - CSRF. Время - по Бишкеку (`+06:00`).

| Метод и адрес | Назначение |
| --- | --- |
| `GET /api/chats?page=0&size=20` | Список диалогов: действующие договорённости и завершённые или отменённые, если в них есть сообщения. Сначала диалоги с самым свежим сообщением |
| `GET /api/chats/unread-count` | Непрочитанные во всех диалогах: `{"count": 3, "dialogs": 2}` - сообщений и диалогов, где они есть |
| `GET /api/chats/auto-reply` | Настройки автоответчика: `{"enabled": true, "text": "..."}` |
| `PUT /api/chats/auto-reply` | Сохранить настройки автоответчика |
| `GET /api/chats/{type}/{orderId}` | Шапка диалога: собеседник, условия заказа, можно ли писать, счётчики |
| `GET /api/chats/{type}/{orderId}/messages` | История частями |
| `POST /api/chats/{type}/{orderId}/messages` | Отправить сообщение |
| `POST /api/chats/{type}/{orderId}/read` | Отметить сообщения прочитанными |

`ChatSummaryResponse` (элемент списка):

```json
{
  "orderType": "PASSENGER",
  "orderId": "uuid",
  "orderStatus": "CONFIRMED",
  "canSend": true,
  "myRole": "DRIVER",
  "interlocutor": {"id": "uuid", "name": "Айбек"},
  "from": "Бишкек",
  "to": "Нарын",
  "departureAt": "2026-11-08T09:00:00+06:00",
  "date": null,
  "lastMessage": {"id": 42, "text": "Буду у ТЦ в 8:50", "mine": false, "automatic": false, "createdAt": "2026-11-07T18:10:05+06:00"},
  "unreadCount": 2,
  "lastActivityAt": "2026-11-07T18:10:05+06:00"
}
```

`lastActivityAt` - время последнего сообщения, а если сообщений нет - последнего изменения заказа; по нему отсортирован список.

`lastMessage` - `null`, если сообщений ещё нет; `text` - первые 200 символов. `departureAt` или `date` заполняется в зависимости от вида перевозки. Получение списка не сбрасывает непрочитанные.

`ChatResponse` (шапка): `orderType`, `orderId`, `orderStatus`, `canSend`, `myRole` (`CUSTOMER` или `DRIVER`), `interlocutor` (`id`, `name`), `conditions` (тот же объект условий, что в разделе 23), `link` (страница заказа), `lastMessageId`, `lastReadMessageId` (моя отметка), `unreadCount`, `interlocutorLastReadMessageId` (отметка собеседника: мои сообщения с `id` не больше неё он прочитал, клиент показывает у них «Прочитано»).

### История частями

`GET /api/chats/{type}/{orderId}/messages` возвращает `{"items": [...], "hasMore": true, "interlocutorLastReadMessageId": 41}`. Последнее поле — текущая отметка прочтения собеседника; клиент обновляет по нему статус «Прочитано» при каждом опросе новых сообщений. Сообщения всегда идут от старых к новым и упорядочены по `id`: он растёт в порядке сохранения на сервере.

| Параметры | Что возвращается | `hasMore` |
| --- | --- | --- |
| без курсора | последние `limit` сообщений | есть ли более старые |
| `before={id}` | до `limit` сообщений с `id` меньше указанного, ближайшие к нему | есть ли ещё более старые |
| `after={id}` | до `limit` сообщений с `id` больше указанного, начиная с самых ранних | есть ли ещё более новые |

`limit` - от 1 до 100, по умолчанию 30. `before` и `after` вместе передавать нельзя: `400 invalid_request`.

`ChatMessageResponse`:

```json
{"id": 42, "senderId": "uuid", "senderRole": "CUSTOMER", "mine": true, "text": "Здравствуйте!", "createdAt": "2026-11-07T18:10:05+06:00", "clientMessageId": "uuid", "automatic": false}
```

`clientMessageId` возвращается только в своих сообщениях. `automatic = true` - сообщение отправил автоответчик, а не сам участник.

### Отправка

`POST /api/chats/PASSENGER/{orderId}/messages`

```json
{"clientMessageId": "8d7c2f0e-6a7b-4c1d-9a55-2f1b7c0e9d31", "text": "Здравствуйте! Где вас забрать?"}
```

- `clientMessageId` - UUID, который интерфейс создаёт один раз для сообщения (`crypto.randomUUID()`) и передаёт при повторной попытке. Повтор с тем же `clientMessageId` не создаёт дубль: возвращается уже сохранённое сообщение с кодом `200`. Новое сообщение - `201`.
- `text` - до 2000 символов. Пробелы по краям обрезаются. Пустой текст или текст из одних пробелов: `400 validation_failed`, `fieldErrors.text = required`. Длиннее 2000: `fieldErrors.text = invalid_length`.
- Время сообщения ставит сервер. Своё сообщение сразу считается прочитанным отправителем.

### Прочтение

`POST /api/chats/PASSENGER/{orderId}/read`

```json
{"lastMessageId": 42}
```

Отмечает прочитанными все сообщения этого диалога до `lastMessageId` включительно. Отметка только растёт: старый `lastMessageId` её не уменьшает. Значение больше последнего сообщения ограничивается последним. Ответ: `{"lastReadMessageId": 42, "unreadCount": 0}`. Непрочитанными считаются сообщения собеседника после отметки. Отправка своего сообщения сдвигает только свою отметку, поэтому открытие переписки отправителем не меняет статус его исходящих. Отметка и история хранятся в базе и сохраняются после повторного входа и перезапуска.

### Обновление без перезагрузки страницы

Push-канала нет, интерфейс опрашивает сервер:

- открытый чат: каждые 3-5 секунд `GET .../messages?after={id последнего показанного}`; полученные сообщения добавить в конец, затем `POST .../read` с id последнего;
- список диалогов: каждые 15-30 секунд `GET /api/chats`;
- значок в шапке: каждые 30 секунд `GET /api/chats/unread-count`;
- подгрузка старых: при прокрутке вверх `GET .../messages?before={id первого показанного}`, пока `hasMore = true`;
- после `409 chat_closed` перестать опрашивать на отправку и показать, что переписка закрыта; история остаётся доступной.

Курсор по `id` гарантирует, что при загрузке частями сообщения не теряются и не повторяются: отправки в одну переписку выполняются последовательно под блокировкой заказа.

### Автоответчик (#109)

Каждый пользователь может включить один заранее заданный текст ответа.

`PUT /api/chats/auto-reply`

```json
{"enabled": true, "text": "Сейчас в дороге, отвечу позже."}
```

- `text` - до 500 символов, пробелы по краям обрезаются. При `enabled = true` пустой текст: `400 validation_failed`, `fieldErrors.text = required`. Длиннее 500: `invalid_length`. Выключить: `{"enabled": false, "text": "..."}`, текст сохраняется.
- Условие срабатывания: собеседник отправил сообщение, у получателя автоответчик включён, и получатель ещё не писал в этой переписке. Тогда сразу после сообщения собеседника сервер добавляет одно сообщение от имени получателя с `automatic = true`.
- В каждой переписке автоответ приходит не больше одного раза (уникальный индекс в базе). Автоответ не вызывает другой автоответ, поэтому цепочки невозможны. Опрос и обновление чата автоответ не отправляют.
- Автоответ не отмечает сообщения прочитанными за получателя: у получателя остаётся непрочитанное сообщение собеседника.
- Внешние сервисы и ИИ не используются.

### Интерфейс (#109)

Раздел «Сообщения» - страница `/messages.html`, диалог открывается по `/messages.html?type={type}&id={orderId}`. Значок в шапке показывает число диалогов с непрочитанными (`dialogs`). Кнопка «Написать» есть в подробностях принятого заказа рядом с контактами. На компьютере список и переписка показаны рядом, на телефоне - отдельными экранами. Открытый диалог опрашивает `messages?after` каждые 4 секунды, пока вкладка видима и заказ не закрыт; после ошибки сети интервал увеличивается до 30 секунд, а при восстановлении связи опрос продолжается. Неотправленное сообщение можно повторить с тем же `clientMessageId`, поэтому дубль не появится.

### Просмотр администратором

`GET /api/admin/orders/{type}/{orderId}/chat?reason=...&before={id}&limit=30` - только роль `ADMIN`.

- `reason` обязателен (до 1000 символов), например «Жалоба по заказу от 07.11». Пустой: `400 validation_failed`, `fieldErrors.reason = required`.
- Каждый запрос записывается в журнал действий: `action = CHAT_VIEWED`, `targetType = ORDER`, `targetKind = {type}`, `targetId = {orderId}`, причина и параметры просмотра. Журнал доступен через `GET /api/admin/actions`.
- Просмотр не отмечает сообщения прочитанными за участников и не меняет их счётчики.
- Ответ `AdminChatResponse`: `orderType`, `orderId`, `orderStatus`, `conditions`, `customer`, `driver`, `items` (сообщения с `senderRole`, `mine = false`), `hasMore`. Подгрузка старых - параметр `before`.

Просмотр разрешён только при наличии жалобы по этому заказу в статусе `IN_REVIEW`. Если жалобы нет, она новая или уже закрыта, сервер возвращает `403 complaint_review_required`. В журнал просмотра записывается ID жалобы. Просмотр не меняет отметки прочтения участников.

### Ошибки

| Код | Когда |
| --- | --- |
| `404 not_found` | заказа нет, вы не участник или перевозчик ещё не выбран |
| `409 chat_not_available` | заказ ещё не принят |
| `409 chat_closed` | заказ завершён или отменён, отправка закрыта |
| `400 validation_failed` | пустой или слишком длинный текст, нет `clientMessageId`, отрицательный `lastMessageId`, пустая причина просмотра |
| `400 invalid_request` | неверные `limit`, `before`, `after`, `page`, `size` |

### Хранение

Миграция `024-order-chat`:

- `chat_conversations` - одна переписка на заказ (`order_type`, `order_id` уникальны), участники `customer_id`, `driver_id`. Создаётся при первом сообщении;
- `chat_messages` - сообщения: `id` (растущий номер), отправитель, текст до 2000 символов, `client_message_id` (уникален в паре переписка + отправитель), `created_at`;
- `chat_read_states` - отметка прочтения каждого участника (`last_read_message_id`);
- в `admin_actions` добавлен тип действия `CHAT_VIEWED`.

Миграция `028-chat-auto-reply`:

- `chat_messages.automatic` - признак автоответа; уникальный индекс `(conversation_id, sender_id) where automatic` - не больше одного автоответа от участника в переписке;
- `chat_auto_replies` - настройки автоответчика: `user_id`, `enabled`, `body` (до 500 символов), `updated_at`.

Не входят: фотографии и голосовые сообщения, редактирование и удаление, индикатор «печатает», переписка до принятия заказа, WebSocket, ИИ-помощник.

## 30. Расчётный баланс водителя (#107)

Раздел `/balance.html` доступен из профиля водителя. Баланс общий для аккаунта, в сомах (`KGS`). Существующие и новые водители начинают с `0.00`. Заказы, завершённые до внедрения баланса, не списываются задним числом.

### API

Все запросы требуют авторизации и роли `DRIVER`. ID владельца берётся только из сессии.

| Метод и адрес | Результат |
| --- | --- |
| `GET /api/balance` | `amount`, `currency`, `restricted` (сумма меньше нуля) |
| `POST /api/balance/top-ups` | Демонстрационное пополнение своего баланса; `amount`, `requestId`; CSRF обязателен |
| `GET /api/balance/operations?page=0&size=20&direction=ALL` | Страница `items`, `page`, `size`, `totalElements`; размер 1..100. `direction`: `ALL` - все, `IN` - пополнения (сумма больше 0), `OUT` - списания (сумма меньше 0); другое значение - `400 validation_failed` с `fieldErrors.direction = invalid` |
| `GET /api/balance/operations/{id}` | Операция своего аккаунта; для чужой операции 404 |

Операция содержит `id`, `type`, знаковую `amount`, `balanceAfter`, `reason`, `createdAt`, `orderType`, `orderId`, `orderLink`, `orderAmount`, `commissionPercent`, `commissionEnabled`, `commissionScope`. Списание имеет отрицательную сумму. Типы: `TOP_UP`, `COMMISSION`, `ADJUSTMENT`, `REFUND`, `SERVICE_PAYMENT`. Даты возвращаются в часовом поясе Бишкека. История упорядочена по `createdAt DESC, id DESC`.

Кнопка «Пополнить баланс» открывает то же представление карты и поля, что используются для оплаты продвижения, и поле суммы. Административные пополнения и корректировки по-прежнему описаны в разделе 31.

`POST /api/balance/top-ups` принимает `{"amount":"500.00","requestId":"0b8f8f2e-5d0c-4b8b-9f3a-2a1d6c7e9f10"}` и возвращает `200` с операцией `TOP_UP`. Сумма от `0.01` до `1000000000.00`, максимум два дробных знака; отрицательная, нулевая, отсутствующая и чрезмерно точная сумма дают `400 validation_failed`. `requestId` — обязательный UUID. Владелец определяется из сессии; поля выбора получателя и произвольного основания отсутствуют. Клиенту без роли DRIVER — `403`, гостю — `401`, без CSRF — `403`.

Это демонстрационный сценарий без банковского эквайринга, как существующая прямая оплата продвижения. Реквизиты карты остаются в памяти формы, не передаются и не сохраняются. В операции сохраняются положительная сумма, исходный `balanceAfter`, инициатор-владелец, `requestId` и основание `DEMO_CARD_TOP_UP` (в интерфейсе «Пополнение картой»). Такая операция не создаёт запись административного действия и не входит в доход по комиссиям.

Зачисление и запись операции входят в одну транзакцию с блокировкой строки баланса `FOR UPDATE`. Идентичный повтор возвращает исходную операцию без второго зачисления, даже если позднее баланс уже менялся. Другая сумма, другой владелец или совпадение ключа с иным видом операции — `409 request_id_reused`. После потери ответа повтор сохраняет сумму и ключ при закрытии и повторном открытии окна; реквизиты карты в `sessionStorage` не попадают. После успеха обновляются баланс, ограничения по задолженности и первая страница истории.

### Списание

После завершения заказа `CommissionServiceImpl` выбирает действующую настройку: транспорт, затем услуга, затем общая. Ставка, её источник, стоимость заказа и итог сохраняются в операции. Изменение тарифов не меняет историю. Округление комиссии до двух знаков: `HALF_UP`.

| Заказ | База расчёта |
| --- | --- |
| Пассажир поездки | Согласованная цена одного места, отдельная операция на заявку |
| Посылка в поездке | Принятая цена посылки |
| Груз и животные | Цена выбранного предложения |
| Отдельная посылка | Цена выбранного предложения |
| «Мне нужно ехать» | Цена предложения за одного пассажира × число пассажиров |
| Свободный транспорт, `PER_TRIP` | Цена за поездку из объявления |
| Свободный транспорт, `PER_HOUR` или `NEGOTIABLE` | Согласованная стоимость `agreedPrice`, зафиксированная при принятии заявки |

Для свободного транспорта комиссия считается от `agreedPrice`, зафиксированной при принятии заявки (раздел 31). Тело `{"totalPrice":"2400.00"}` в `POST /api/free-transport-requests/{id}/complete` учитывается только для заказов, принятых до появления `agreedPrice`, у которых цена не за поездку. Если суммы нет, возвращается `409 order_total_required` при любой настройке комиссии, заказ остаётся принятым. Отсутствие суммы не считается нулевой ценой. Нулевая и отключённая комиссия по-прежнему создают нулевую операцию, но с указанной суммой заказа.

Расчёт комиссии поддерживает общую сумму до 17 целых и 2 дробных знаков, чтобы несколько мест с допустимой ценой за пассажира не переполняли расчёт. Пользовательские поля цены сохраняют прежние ограничения.

При нулевой или отключённой комиссии сохраняется операция на `0.00`. Отмена и незавершённые заказы ничего не списывают. Повторное завершение ничего не меняет. Изменение заказа, баланса и операция выполняются в одной транзакции; баланс блокируется `FOR UPDATE`. Уникальный индекс допускает одну `COMMISSION` на пару `orderType + orderId`.

### Отрицательный баланс

Списание может увести сумму в минус. При `amount < 0` сервер запрещает новые поездки, объявления свободного транспорта, предложения водителя, предложение цены посылки и принятие новых заказов. При выборе старого предложения клиентом баланс выбранного водителя проверяется ещё раз. Ответ: `409 driver_balance_negative`.

Вход, история, клиентские функции, отмена и завершение уже принятых заказов остаются доступны. При сумме `0.00` и выше ограничение снимается автоматически. Экран обновляет баланс после действия с заказом и периодически проверяет изменения; отдельный флаг блокировки в базе не хранится.

### Для #108

Миграция `027-driver-balance` создаёт `driver_balances` и `balance_operations`. Административные пополнения и корректировки описаны в разделе 31.

## Статистика администратора (#106)

`GET /api/admin/statistics?period=30d` — доступ только роли `ADMIN` (гость: 401,
обычный пользователь/водитель: 403). Не изменяет заказы, настройки или баланс.

Параметры:

| Параметр | Значения |
| --- | --- |
| `period` | `today`, `7d`, `30d` (по умолчанию), `all`, `custom` |
| `start`, `end` | Для `custom`: даты `YYYY-MM-DD`, обе обязательны, конец включён |

Все календарные границы определяются по `Asia/Bishkek`. Скользящие периоды включают
сегодня и предыдущие 6/29 дней. В ответе `from` включительно, `to` исключительно.
Поле `daily[].day` содержит календарную дату `YYYY-MM-DD` без времени.
Будущий конец произвольного периода, обратный диапазон, даты до 1970 года,
неизвестный период и неверный формат дат возвращают 400 `invalid_request`.
`all` означает данные с 1970-01-01 до конца сегодняшнего дня.

Ответ (денежные значения — числа в KGS):

```json
{
  "from": "2026-11-07T00:00:00+06:00",
  "to": "2026-11-08T00:00:00+06:00",
  "currency": "KGS",
  "metrics": {
    "users": 2, "drivers": 1, "vehicles": 1,
    "created": 3, "completed": 1, "cancelled": 1,
    "turnover": 1500.00, "commissions": 150.00
  },
  "types": [{"type": "PASSENGER", "count": 3}],
  "daily": [{"day": "2026-11-07", "users": 2, "drivers": 1, "vehicles": 1, "created": 3, "completed": 1, "cancelled": 1, "turnover": 1500.00, "commission": 150.00}]
}
```

Правила учёта:

- `users`, `drivers`, `vehicles` — регистрации за выбранный период; водитель
  определяется по текущему наличию роли DRIVER. Для общих количеств выбрать `all`.
- Каждый объект в `passenger_requests`, `parcel_requests`, `cargo_requests`,
  `parcel_orders`, `ride_requests`, `free_transport_requests` — отдельный заказ,
  даже без выбранного исполнителя. Объявления `trips`/`free_transports` заказами
  не являются. Предложения исполнителей не умножают число заказов.
- `created` и распределение типов — по дате создания. Пассажирские заявки и RIDE
  объединяются в PASSENGER, посылки — в PARCEL, грузы/животные/заявки на свободный
  транспорт — в CARGO. Внутренние типы сохраняются для идентификации начислений.
- Завершения и отмены — по истории соответствующего статуса; при отсутствии
  истории используются время начисления (для завершений) и `updated_at`.
  Текущее состояние должно быть соответственно COMPLETED или CANCELLED.
- Оборот — сумма окончательных стоимостей завершённых заявок. Приоритет имеет
  неизменяемый `balance_operations.order_amount`; для старых заказов без операции
  используется согласованная цена пассажира/посылки, выбранного предложения либо
  цена свободного транспорта. RIDE учитывает стоимость всех пассажиров.
  Отсутствующая цена даёт 0. Для старой почасовой/договорной перевозки без
  сохранённой итоговой стоимости оборот не восстанавливается из ставки.
- Комиссии — только отрицательная сумма сохранённых операций COMMISSION,
  связанных с завершёнными заказами, по дате операции. Настройки процентов,
  пополнения, корректировки и возвраты сюда не входят. Это начисленные комиссии,
  а не подтверждённые денежные поступления и не чистая выручка после возвратов.
- Механизм варианта Б уже имеется в исходном архиве (#027): завершение и начисление
  выполняются в одной транзакции, сохраняются цена и применённые правила комиссии;
  блокировка баланса и уникальный индекс `(order_type, order_id)` для COMMISSION
  обеспечивают идемпотентность, включая одновременные запросы. Исторические заказы
  задним числом не начисляются. Изменение настроек не пересчитывает операции.
- Агрегация выполняется PostgreSQL, в память приложения попадают только итоговые
  показатели и дневные строки. Три выборки выполняются в согласованном снимке
  REPEATABLE_READ. Пропущенные дни заполняются нулями; для `all` — начиная с первого
  события в периоде. При отсутствии событий `daily` и `types` пустые, показатели 0.

Интерфейс: `/admin.html?tab=statistics`, Recharts, RU/KY, карточки, три диаграммы,
предустановленные и произвольный периоды, загрузка/ошибка с повтором/пустое состояние.

## 31. Балансы водителей в админ-панели (#108)

Раздел «Балансы водителей» в админ-панели (`/admin.html?tab=balances`) позволяет найти водителя, посмотреть баланс и историю операций, вручную пополнить баланс или скорректировать его. Отдельной таблицы баланса и отдельного журнала нет: используются `driver_balances`, `balance_operations` и общий сервис баланса из раздела 30, а действия администратора дополнительно пишутся в журнал действий (раздел 23).

Все адреса доступны только роли ADMIN: гость получает `401 authentication_required`, пользователь и водитель — `403 forbidden`. Изменяющие запросы требуют CSRF.

| Метод и адрес | Запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/admin/balances` | q, sign, sort, page, size | 200 AdminDriverBalancePage | 400 invalid_request |
| GET `/api/admin/balances/{driverId}` | — | 200 AdminDriverBalanceResponse | 404 not_found |
| GET `/api/admin/balances/{driverId}/operations` | type, from, to, page, size | 200 страница AdminBalanceOperationResponse | 400 invalid_request; 404 not_found |
| GET `/api/admin/balances/{driverId}/operations/{operationId}` | — | 200 `{"operation": AdminBalanceOperationResponse, "adminActions": [...]}` | 404 not_found |
| POST `/api/admin/balances/{driverId}/top-ups` | BalanceTopUpRequest | 201 AdminBalanceOperationResult; повтор — 200 | 400 validation_failed; 404 not_found; 409 request_id_reused |
| POST `/api/admin/balances/{driverId}/adjustments` | BalanceAdjustmentRequest | 201 AdminBalanceOperationResult; повтор — 200 | 400 validation_failed; 404 not_found; 409 request_id_reused |

`{driverId}` — ID пользователя с ролью DRIVER; для пользователя без этой роли — 404.

### Список

Параметры необязательны и действуют вместе:

- `q` — до 100 символов; подстрока имени или email без учёта регистра, цифры телефона или точный ID водителя;
- `sign` — `NEGATIVE`, `ZERO` или `POSITIVE`;
- `sort` — `amount,asc` (по умолчанию) или `amount,desc`; при равной сумме — по имени и ID;
- `page`, `size` — по разделу 1, размер 1..50.

AdminDriverBalancePage: `items`, `page`, `size`, `totalElements`, `negativeCount` — сколько всего водителей с отрицательным балансом (без учёта фильтров). Элемент: `driver` (`id`, `name`, `email`, `phone`), `amount` (строка с 2 знаками), `negative`, `lastChangedAt` (время последней операции или null). Водитель без строки баланса показывается с `0.00`.

### Карточка водителя

AdminDriverBalanceResponse: `driver`, `amount`, `currency` (`KGS`), `negative`, `canTakeNewOrders` (баланс не отрицательный и нет действующих ограничений), `lastChangedAt`, `operationsCount`, `activeRestrictions` (AdminRestrictionResponse из раздела 23). Данные профиля открываются в существующем разделе пользователей.

### История операций

Сортировка `createdAt DESC, id DESC`. Фильтры: `type` — `TOP_UP`, `ADJUSTMENT`, `COMMISSION`, `REFUND`; `from`, `to` — даты `YYYY-MM-DD` по времени Бишкека включительно; `from` позже `to` — `400 invalid_request`.

AdminBalanceOperationResponse: `id`, `driverId`, `type`, `amount` (со знаком), `balanceBefore`, `balanceAfter`, `reason`, `orderType`, `orderId`, `orderLink`, `orderAmount`, `commissionPercent`, `commissionEnabled`, `commissionScope` — для комиссий по заказам, `createdBy` (id/name администратора; null для автоматических операций), `correctsOperationId`, `createdAt`. Суммы — строки с 2 знаками.

### Пополнение и корректировка

BalanceTopUpRequest:

| Поле | Правило |
| --- | --- |
| `amount` | Обязательно; 0.01–1000000000.00, не более 2 знаков после точки |
| `reason` | Обязательно, основание пополнения, 1–1000 символов после обрезки пробелов |
| `requestId` | Обязательно; UUID, который интерфейс создаёт один раз при открытии формы |

BalanceAdjustmentRequest: `amount` — со знаком, от −1000000000.00 до 1000000000.00, не 0 (`amount: invalid`); `reason` — причина корректировки; `requestId`; `correctsOperationId` — необязательно, ID исправляемой операции того же водителя (иначе `correctsOperationId: invalid`).

Пример: `{"amount":"500.00","reason":"Наличные в офисе, квитанция 15","requestId":"0b8f8f2e-5d0c-4b8b-9f3a-2a1d6c7e9f10"}`.

AdminBalanceOperationResult: `operation` (AdminBalanceOperationResponse), `balance` (AdminDriverBalanceResponse после операции), `repeated` (true, если запрос с этим `requestId` уже был проведён).

Правила:

- операция выполняется через общий сервис баланса в одной транзакции: строка баланса блокируется `FOR UPDATE`, сумма меняется, операция сохраняется с `balanceAfter`, автором и основанием, в журнал пишется `BALANCE_TOPPED_UP` или `BALANCE_ADJUSTED`;
- итоговый баланс передать нельзя: меняется только на сумму операции;
- при повторе с тем же `requestId` сервер сравнивает с проведённой операцией водителя, тип операции, сумму (по числовому значению: `500` и `500.00` — одна сумма), основание (после обрезки пробелов по краям) и `correctsOperationId` (для корректировок; у пополнения его нет). Если всё совпадает, возвращает первоначальную операцию и текущий баланс водителя (200, `repeated=true`) и ничего не меняет. Если отличается хотя бы одно поле — `409 request_id_reused`; баланс, исходная операция, её основание, ссылка и журнал действий не меняются. Сравнение выполняется под блокировкой баланса водителя, а уникальный индекс по `requestId` исключает дубль при одновременных запросах; правило действует и для операций, проведённых до его введения;
- интерфейс создаёт `requestId` один раз при открытии формы. После отправки данные формы фиксируются: если ответ не получен (сеть, ошибка 5xx) или пришёл 409, повтор отправляется с тем же `requestId` и теми же значениями, новый `requestId` автоматически не создаётся. Изменить данные можно только в новой форме. При 400 и 404 операция не проведена, и форму можно исправить;
- одновременные операции по одному водителю выполняются по очереди, ни одно изменение не теряется;
- проведённые операции не изменяются: обновление строки в `balance_operations` запрещено триггером. Ошибку исправляет новая корректировка с `correctsOperationId`;
- корректировка может увести баланс в минус;
- ручное пополнение — это запись администратора, а не подтверждённая банковская оплата.

### Ограничения водителя

Отдельной логики блокировок в разделе нет. Запрет новых действий при отрицательном балансе (раздел 30) проверяется по текущей сумме при каждом действии водителя. Поэтому после пополнения до `0.00` и выше водитель сразу снова может публиковать поездки, отправлять предложения и принимать заказы, а `/api/balance` водителя показывает новую сумму и `restricted=false`. Ограничения модерации (раздел 23) пополнение не снимает.

### Журнал

| action | targetType / targetKind / targetId | userId | changes |
| --- | --- | --- | --- |
| `BALANCE_TOPPED_UP` | BALANCE_OPERATION / TOP_UP / ID операции | водитель | `amount`, `balance: {from, to}` |
| `BALANCE_ADJUSTED` | BALANCE_OPERATION / ADJUSTMENT / ID операции | водитель | `amount`, `balance: {from, to}`, `correctsOperationId` |

### Хранение и проверка

Миграция `028-admin-driver-balances` добавляет в `balance_operations` колонки `created_by_id`, `request_id` (уникальный), `corrects_operation_id`, проверки знака суммы и триггер, запрещающий изменение операций, а также новые действия журнала. Все данные сохраняются после перезапуска.

Проверки: `AdminDriverBalanceIntegrationTest` — доступ, поиск, фильтры, сортировка, пагинация, пополнение, отклонение некорректных сумм, обязательность основания, автор, повторный запрос, корректировка в обе стороны, история с фильтрами, неизменяемость операций, восстановление действий водителя после пополнения; `AdminDriverBalanceConcurrencyTest` — одновременные повторы одного пополнения и одновременные разные операции.

## 32. Публичные номера заказов и публикаций (#118)

Ответы публикаций, индивидуальных заявок, истории заказа, административных списков и `/api/my/activity` содержат `publicId`, например `SGO7K2M9P4A`. В интерфейсе номер отображается как `#SGO7K2M9P4A`. UUID в поле `id`, адресах API и связях не меняется. Номер назначает база данных; в запросах создания или редактирования его передавать не нужно.

У поездки и каждой заявки пассажира или отправителя разные номера. Предложения водителей используют номер связанной публикации. Самостоятельная заявка на груз, посылку или поиск водителя сохраняет свой номер после выбора исполнителя, отмены и завершения.

`GET /api/admin/orders?q=%23sgo7k2m9p4a` и `GET /api/admin/listings?q=SGO7K2M9P4A` находят точное совпадение номера. Символ `#` необязателен, регистр не учитывается. Фильтры типа, статуса, участника/автора и пагинация применяются вместе с поиском. Обычный текстовый поиск публикаций сохраняется. Неизвестный номер возвращает пустой список.

В ответах жалоб поле `orderPublicId` содержит номер конкретного заказа, на который подана жалоба. При создании жалобы по-прежнему передаются `orderType` и внутренний `orderId`; сервер проверяет участие автора в заказе. Публичный номер не даёт доступа к чужим заявкам, контактам или жалобам.


### Редактирование открытой публикации

- `PATCH /api/animal-requests/{id}/count` принимает `{"animalCount":12}`. Владелец может изменить количество до выбора водителя, пока заявка открыта. Ответ 204. При создании и изменении допустимы целые числа от 1 до 10 000 включительно.
- `GET /api/ride-requests/{id}/telegram-contact` возвращает владельцу пассажирской заявки её контакт Telegram. Пока заявка открыта, владелец может изменить его через `PATCH` по тому же адресу с телом `{"telegramContact":"@example_name"}`. Изменение сохраняется только в этой заявке.
- После выбора водителя контакт пассажира доступен участникам через `GET /api/ride-requests/{id}/contacts` в `client.telegramContact`. Публичный просмотр и поиск возвращают только способ связи. У старых заявок без отдельного контакта сохраняется связь по телефону.

## 33. Контроль отмен заказов (#150)

Правила учёта и передачи на рассмотрение описаны в [cancellations.md](cancellations.md). Все адреса доступны только роли ADMIN.

| Метод и адрес | Тело / параметры | Ответ | Ошибки |
| --- | --- | --- | --- |
| `GET /api/admin/cancellation-reviews` | `status` (`OPEN`/`CLOSED`, необязательно), `page`, `size` 1..50 | 200 `PageResponse<CancellationReviewSummaryResponse>`, новые изменения сначала | 400 invalid_request |
| `GET /api/admin/cancellation-reviews/{id}` | — | 200 `CancellationReviewResponse` | 404 |
| `POST /api/admin/cancellation-reviews/{id}/decision` | `CancellationDecisionRequest` | 200 `CancellationReviewResponse` | 400 validation_failed; 404; 409 review_closed, restriction_already_active, cannot_restrict_admin |
| `POST /api/admin/cancellations/{id}/excuse` | `ReasonRequest` | 200 `CancellationResponse` | 400 validation_failed; 404; 409 invalid_state для отмены администратором |
| `GET /api/admin/users/{id}/cancellations` | — | 200 `UserCancellationStatsResponse` | 404 |

| Модель | Поля |
| --- | --- |
| `CancellationDecisionRequest` | `decision`: `NO_ACTION` / `RESTRICT` / `BLOCK`; `reason`: обязательно ≤1000; `permanent`: boolean; `endsAt`: время с `+06:00`, обязательно для `RESTRICT` и `BLOCK` без `permanent` |
| `CancellationReviewSummaryResponse` | `id`, `user` (`id`, `name`, `email`, `phone`), `role` (`CLIENT`/`DRIVER`), `status`, `periodFrom`, `periodTo`, `agreedOrders`, `cancelledOrders`, `sharePercent`, `decision`, `decisionReason`, `decidedBy`, `decidedAt`, `restrictionId`, `createdAt`, `updatedAt`. У открытой записи показатели и `periodTo` считаются на момент запроса |
| `CancellationReviewResponse` | `review`, `rules` (`periodDays`, `countThreshold`, `sharePercent`, `shareMinOrders`), `cancellations` (отмены за период, включая неучитываемые), `previousReviews` (закрытые записи пользователя), `activeRestrictions` |
| `CancellationResponse` | `id`, `orderType`, `orderId`, `initiatorRole`, `reason` (`PARTICIPANT_CANCELLED` / `PUBLICATION_CANCELLED`), `cancelledAt`, `excused`, `excusedReason`, `excusedBy`, `excusedAt` |
| `UserCancellationStatsResponse` | `rules`, `periodFrom`, `periodTo`, `roles` (`role`, `agreedOrders`, `cancelledOrders`, `sharePercent`, `thresholdExceeded`), `openReviewId` |

`orderType` и `orderId` совпадают с адресами `GET /api/admin/orders/{type}/{id}`.

Пример решения:

```json
{"decision":"RESTRICT","reason":"Систематические отмены подтверждённых поездок","permanent":false,"endsAt":"2026-12-01T00:00:00+06:00"}
```

Хранение: миграция `032-cancellation-reviews` создаёт таблицы `order_cancellations`, `cancellation_reviews` и представление `agreed_orders`.

Проверки: `CancellationPolicyTest` — границы порогов; `CancellationServiceTest` — учёт обеих ролей, повторные отмены, отсутствие второй открытой записи, обновление статистики, начало периода после решения, отмены администратором; `AdminCancellationReviewServiceTest` — решения без ограничения, с ограничением и блокировкой, повторное решение, откат при ошибке ограничения, неучитываемые отмены; `AdminApiAccessIntegrationTest` — доступ только для ADMIN.

## Способ связи в публикациях

При создании поездки, свободного транспорта, пассажирской заявки, заявки на груз, животных или посылку автор выбирает звонок (`CALL`), WhatsApp (`WHATSAPP`) или Telegram (`TELEGRAM`). Поле `contactMethod` содержит предпочтение автора конкретной публикации. Для клиентов прежних версий оно остаётся необязательным везде, кроме пассажирской заявки.

Для Telegram форма передаёт `telegramContact`: имя пользователя, ссылку t.me или международный номер. Публичная карточка содержит только способ связи. Адрес доступен участникам через существующий ресурс контактов после согласования. В поездке и свободном транспорте предпочтение относится к водителю, в пассажирской заявке, грузе, перевозке животных и посылке к клиенту. Контакт получателя животных хранится отдельно.

## 31. Завершение, отказ водителя, договорная цена и изменение публикаций (#154)

### Завершение не раньше отправления (BR-08)

Завершить заказ можно только после наступления даты и времени отправления. Проверка выполняется на сервере, время сравнивается как момент времени, даты без времени считаются от начала дня по Бишкеку (`Asia/Bishkek`).

| Заказ | Время, с которого доступно завершение |
| --- | --- |
| Поездка водителя | `departureAt` поездки |
| Груз, животные, «Мне нужно ехать» | `departureAt` заявки |
| Отдельная посылка | `pickupAt` выбранного предложения |
| Свободный транспорт | Начало запрошенного дня, но не раньше `availableFrom` объявления |

Ранняя попытка возвращает `409 departure_not_reached`. Статусы, отзывы и баланс не меняются. Наступление времени само заказ не завершает: остальные условия завершения (выбранный исполнитель, статус, права) проверяются как раньше. Повторное завершение возвращает текущий результат и не создаёт второго начисления. В `FreeTransportRequestResponse` поле `departed` показывает, наступило ли это время. В интерфейсе вместо кнопки «Завершить» показывается время, после которого действие станет доступно.

### Отказ водителя от заявки пассажира (BR-09)

Самостоятельная заявка «Мне нужно ехать» (`ride-requests`) и заявка пассажира на поездку водителя (`passenger-requests`) обрабатываются по-разному.

- Если выбранный водитель вызывает `POST /api/ride-requests/{id}/cancel`, его предложение получает `CANCELLED`, отмена записывается на водителя, а заявка возвращается в `OPEN`.
- При актуальной дате заявка снова видна в поиске и принимает предложения. Пассажир получает уведомление `ORDER_CANCELLED` с причиной `returned_to_search`.
- Если дата уже прошла, заявка остаётся `OPEN` с `active=false` и в поиск не попадает. Причина в уведомлении — `repost_needed`, владельцу предлагается повторная публикация.
- История статусов и прежнее предложение сохраняются. Повторный вызов тем же водителем возвращает текущее состояние.
- Отмена пассажиром по-прежнему переводит заявку в `CANCELLED`, её не восстанавливают.
- Отмена поездки водителем отменяет заявки пассажиров на эту поездку. Поездка автоматически не восстанавливается.

Отмены учитываются отдельно для каждого участника заказа (миграция `035-order-cancellation-initiators`). Если от одной заявки последовательно отказались два водителя, каждому засчитывается своя отмена.

### Договорная цена свободного транспорта (BR-11)

`POST /api/free-transport-requests/{id}/accept` принимает тело `AcceptTransportRequest`:

```json
{"agreedPrice": 2400}
```

| Цена объявления | Что сохраняется в `agreedPrice` |
| --- | --- |
| `PER_TRIP` | Цена объявления на момент принятия; значение из тела не используется |
| `PER_HOUR`, `NEGOTIABLE` | Сумма из тела, согласованная с клиентом; без неё `400 validation_failed` с `agreedPrice: required`, заявка остаётся `PENDING` |

Сумма неотрицательная, до 10 целых и 2 дробных знаков. Она возвращается в `FreeTransportRequestResponse.agreedPrice` и видна обоим участникам, в «Моих», в карточке заказа администратора и в статистике. Последующее изменение цены объявления не меняет сумму принятого заказа. Комиссия начисляется один раз при завершении от `agreedPrice`. Текст «Договорная» не используется как сумма.

Хранение: миграция `034-free-transport-agreed-price` добавляет `free_transport_requests.agreed_price`.

### Изменение публикаций

| Метод и путь | Кто | Когда доступно |
| --- | --- | --- |
| PUT `/api/trips/{id}` | Водитель-автор | `PUBLISHED`, будущая дата, нет подтверждённых пассажиров и посылок |
| PUT `/api/ride-requests/{id}` | Автор | `OPEN`, будущая дата, водитель не выбран |
| PUT `/api/cargo-requests/{id}` | Автор | `OPEN`, будущая дата, водитель не выбран |
| PUT `/api/animal-requests/{id}` | Автор | `OPEN`, будущая дата, водитель не выбран; получатель меняется через `PATCH /api/animal-requests/{id}/recipient` |
| PUT `/api/parcel-orders/{id}` | Автор | `OPEN`, дата не прошла, водитель не выбран |
| PUT `/api/free-transports/{id}` | Водитель-автор | `OPEN`, период не истёк, заявка клиента не принята |

Тело совпадает с телом создания, все поля проверяются заново. Ответы: `200` с обновлённой публикацией, `403 forbidden` для чужой публикации, `400 validation_failed`, `409 publication_locked`, если исполнитель выбран или есть подтверждённые участники, и `409 publication_closed` для завершённой, отменённой, снятой или истёкшей публикации. Ожидающие заявки и предложения сохраняются.

Для завершённой, отменённой или истёкшей публикации интерфейс предлагает «Опубликовать снова». Форма создания открывается с данными прежней публикации, дату нужно указать заново, и новая публикация проходит обычные проверки создания. После согласования интерфейс показывает, почему условия изменить нельзя.

### Проверки

`OrderLifecycleIntegrationTest` проверяет:
- запрет раннего завершения для всех видов заказов без изменения статусов и баланса;
- завершение после наступления времени и однократное начисление;
- день по Бишкеку для свободного транспорта;
- возврат заявки пассажира в поиск и случай с истёкшей датой;
- фиксацию договорной и фиксированной цены, однократную комиссию и отказ считать отсутствие суммы нулём;
- права на изменение до и после согласования;
- запрет изменения закрытых публикаций.

## 34. Транспорт в админ-панели (#271)

Раздел «Транспорт» показывает все автомобили. Миграция `046-vehicle-restrictions` добавляет в `vehicles` поля `restricted_at`, `restricted_by_id`, `restriction_reason` и действия журнала `VEHICLE_RESTRICTED`, `VEHICLE_RESTRICTION_LIFTED` с `targetType=VEHICLE`.

| Метод и адрес | Доступ и запрос | Ответ | Особые ошибки |
| --- | --- | --- | --- |
| GET `/api/admin/vehicles` | ADMIN; `q` (госномер без учёта регистра, пробелов и дефисов, имя, email или телефон владельца, ID), `type` (код `VEHICLE_TYPE`), `status` (`ACTIVE`/`RESTRICTED`), `page`, `size` | 200 страница AdminVehicleResponse, новые сначала | 400 invalid_request |
| GET `/api/admin/vehicles/{id}` | ADMIN | 200 AdminVehicleResponse | 404 not_found |
| POST `/api/admin/vehicles/{id}/restriction` | ADMIN + CSRF; ReasonRequest `{"reason":"..."}` до 1000 символов | 200 AdminVehicleResponse | 400 validation_failed; 404 not_found; 409 vehicle_restriction_active |
| POST `/api/admin/vehicles/{id}/restriction/lift` | ADMIN + CSRF; `{"reason":"..."}` | 200 AdminVehicleResponse | 400 validation_failed; 404 not_found; 409 vehicle_restriction_not_active |

AdminVehicleResponse: `id`, `type`, `brand`, `model`, `licensePlate`, `color`, `passengerCapacity`, `loadCapacityKg`, `bodyType`, `supportsAnimalTransport`, `owner` (`id`, `name`, `email`, `phone`), `restricted`, `restrictedAt`, `restrictionReason`, `restrictedBy` (`id`, `name` или null), `createdAt`, `updatedAt`.

Пока действует ограничение:

- водитель не может с этим автомобилем публиковать поездку или свободный транспорт, отправлять предложения по заявкам, подтверждать пассажиров и предлагать цену за посылку - 409 `vehicle_restricted`; клиент не может принять предложение такого водителя;
- поездки и свободный транспорт с этим автомобилем не показываются в поиске и популярных направлениях, `acceptingRequests=false`, новые заявки на них - 409 `publication_closed`;
- согласованные заказы, подробности объявлений и переписка остаются доступны участникам и администратору, их можно завершить.

После снятия ограничения автомобиль снова доступен, объявления возвращаются в поиск. Наложение и снятие пишутся в журнал с причиной, администратором и временем; запись открывается фильтром `targetType=VEHICLE&targetId=...` в разделе «Журнал действий».

Водитель узнаёт об ограничении сразу: при наложении и снятии создаются уведомления `VEHICLE_RESTRICTED` и `VEHICLE_RESTRICTION_LIFTED` с причиной из журнала (вкладка водителя, миграция `048-vehicle-restriction-notifications`), а `GET /api/account` возвращает `vehicleRestriction` с причиной и временем. Причина видна только владельцу и администратору, в публичных ответах с автомобилем её нет.
