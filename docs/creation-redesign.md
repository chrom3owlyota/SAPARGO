# Формы создания SAPARGO: габариты, получатель и адаптивность

Дата проверки: 27.11.2026, Бишкек.

Дополнительный патч SAPARGO_creation_dimensions_recipients.patch подготовлен к актуальному коммиту f3238ffc32c80b4d2f9123b3a737aa46e7632f81 (feature/242-create-redesign). Этот коммит уже включает предыдущий SAPARGO_creation_forms_fixes.patch. Повторно применять предыдущий патч не требуется.

## Применение

Из корня проекта:

~~~sh
git apply --check ~/Downloads/SAPARGO_creation_dimensions_recipients.patch
git apply ~/Downloads/SAPARGO_creation_dimensions_recipients.patch
npm run build --prefix frontend
~~~

Затем пересоберите и перезапустите backend обычным для проекта способом. Liquibase применит новую миграцию 039-delivery-size-and-recipient.sql. Она добавляет габариты и получателя посылкам/запросам на транспорт, разрешение домашних животных свободному транспорту и увеличивает точность существующих метровых столбцов груза. Существующие данные не удаляются.

## Габариты

| Сценарий | Изменение |
| --- | --- |
| Отдельная посылка | Три необязательных числовых поля при создании и редактировании вместо текстового размера |
| Посылка или небольшой груз в поездке | Три необязательных поля в запросе; размеры рядом с описанием у отправителя и водителя |
| Грузовая заявка | Ввод, редактирование, карточки, подробности и раздел «Мои» показывают сантиметры |
| Запрос на свободный транспорт | Необязательные поля рядом с описанием; размеры видны в исходящем и входящем запросе |

Порядок везде один: длина × ширина × высота, например 40 × 30 × 20 см. Подписи остаются видимыми. Цифровая клавиатура поддерживает точку и запятую, точность — два знака после разделителя. Частично заполненный блок указывает недостающие стороны; ноль, отрицательные значения и лишняя точность отклоняются. В необязательных блоках все три поля можно оставить пустыми.

Для груза сохранён диапазон 1–3000 см на сторону, соответствующий прежним 0,01–30 м. Пересчёт точный: прежние 2,5 × 1,2 × 0,8 м открываются как 250 × 120 × 80 см. Новые 250,55 см хранятся как 2,5055 м без потери точности. Совместимость с прежними API-полями lengthM/widthM/heightM сохранена.

Текстовые размеры старых посылок и грузов остаются читаемыми. Числовые и однозначные текстовые тройки открываются в новых полях. При изменении других данных исходные размеры не перезаписываются. Явное изменение новых полей заменяет прежние размеры; полная очистка необязательных размеров сохраняется и корректно отражается на экране проверки. API различает отсутствие изменения и явную очистку через sizeChanged.

## Получатель и доступ к контактам

Единый сценарий применён к отдельной посылке, грузовой заявке, посылке/небольшому грузу в поездке и запросу на свободный транспорт. Существующий сценарий перевозки животных использует тот же контроль имени и телефона.

- «Отправитель» сохраняет снимок имени и телефона текущего пользователя.
- «Другой человек» требует имя и корректный телефон с выбранной страной. Ошибки показываются у полей.
- Отправитель видит получателя и может изменить его до подтверждения участия водителя и закрытия редактирования заявки.
- После подтверждения данные доступны только выбранному водителю и отправителю. Ожидающие и посторонние водители получают 404. Контакты не включаются в публичные DTO, поиск или карточки; отдельный ответ API имеет Cache-Control: no-store.
- Подтверждение водителя и изменение получателя блокируют одну и ту же родительскую запись, чтобы изменения не пересекались.
- У старых заявок без получателя отображается «Получатель не указан». Изменение других полей не заполняет и не стирает получателя автоматически.

## Навигация и мобильные шаги

- Последовательность «источник → выбор публикации → форма → Назад» возвращает на выбор публикации. Следующий «Назад» возвращает к источнику.
- После успешной публикации форма заменяется страницей подробностей; её кнопка «Назад» ведёт на главную.
- Во всех шести формах мобильный шаг 4 с проверкой доступен до отправки. Кнопки перехода и отправки разделены, поэтому переход с шага 3 больше не создаёт публикацию.
- Кнопка раскрытия карты перенесена выше информации о расстоянии и времени. Существующая механика карты и восстановления после жестов сохранена.

## Раскладка и тексты

- У посылки блок даты называется «Когда забрать посылку», добавлены пояснения выбора даты и времени; время остаётся необязательным.
- У всех форм заранее зарезервировано место для подсказки Telegram: переключение между звонком и Telegram не меняет высоту блока связи.
- У груза восстановлены карта высотой 380 px на широком экране и вертикальное расположение полей маршрута.
- У животных список получателя привязан к полю, стрелка выровнена. Дополнительные поля другого получателя не увеличивают промежуток между левыми блоками. Комментарий находится на одной линии с типом транспорта и имеет такую же высоту.
- У поездки водителя увеличен внутренний отступ текста «Где могу забрать» от иконки.
- У свободного транспорта добавлена настройка «Можно с домашними животными». Она сохраняется, открывается при редактировании и видна в подробностях.
- На мобильном кнопка багажа растягивается до высоты соседнего комментария.
- Убрана минимальная ширина страницы 980 px в режиме «ПК» и принудительный viewport 1200 px. Меню и действия главной перестраиваются по ширине, без обрезания кнопок. Новые подписи переведены на русский и кыргызский.

## Проверено

- Полный Java-прогон: 868 тестов, 0 ошибок, 0 падений, 0 пропусков. Проверка выполнялась на JDK 17 с отдельной тестовой базой PostgreSQL 18.6; рабочая база приложения не изменялась.
- Liquibase применил все миграции на пустой тестовой базе, Hibernate проверил схему. Новые сквозные проверки покрывают сохранение/перечитывание всех четырёх сценариев, подтверждение выбранного водителя, закрытие редактирования, приватность, точность сантиметров, прежние метры и явную очистку старого текстового размера.
- Сборка npm run build — успешно.
- UI-проверки test:creation-ui, test:animal-recipient-ui, test:phone-ui, test:date-ui, test:publication-navigation и test:search-ui — успешно. Формы проверены на RU/KY; отдельно проверяется переход к шагу 4 всех шести типов без ранней отправки.
- В Chrome проверены 40 сочетаний главной: гость/активная сессия × RU/KY × «Авто»/«ПК» × ширины 320, 375, 768, 1024, 1440 CSS px. Горизонтального переполнения не обнаружено, пункты меню и действия доступны.
- В Chrome пройдена мобильная посылка до проверки на шаге 4: запятая в размере, ошибки недостающих сторон, Telegram, возврат к выбору. На ширине 320 px проверено размещение трёх полей размеров и привязка списка получателя. Публикация в рабочую базу из браузера не отправлялась.
- Измерения в Chrome подтвердили одинаковую высоту блока связи для звонка и Telegram у посылки, животных, поездки и свободного транспорта; неизменный промежуток между левыми блоками животных при выборе другого получателя; одинаковую высоту полей комментария/транспорта и прежнюю высоту карты груза.

Автоматические DOM-проверки используют тестовые ответы API. Ручная проверка проводилась в настольном Chrome с изменением ширины окна; отдельная проверка на физических iOS/Android устройствах не выполнялась.

## Изменённые файлы

Полные пути в исходном проекте после применения патча:

- /Users/yaguzov/IdeaProjects/SAPARGO/docs/creation-redesign.md
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/animal-recipient-ui-checks.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/creation-ui-checks.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/AnimalRecipient.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/free-transport/Details.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/kg.json
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/ru.json
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/layout.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/navigation/creationReturn.ts
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/orders/OrderCard.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/CreatePage.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/DetailsPage.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/SearchPage.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/CreationFrame.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/OfferActions.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/TripActions.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/actions.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/draft.ts
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/animal-recipient.css
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/creation.css
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/feed.css
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/mobile.css
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/types.ts
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/CargoRequestCreateRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/FreeTransportCreateRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/FreeTransportRequestCreateRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/FreeTransportRequestResponse.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/FreeTransportResponse.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/MyActivityResponse.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelCreateRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelOrderCreateRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelOrderResponse.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelRequestResponse.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/CargoRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/FreeTransport.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/FreeTransportRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/ParcelOrder.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/ParcelRequest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/AnimalRecipientService.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/CargoRequestServiceImpl.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/FreeTransportRequestServiceImpl.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/FreeTransportServiceImpl.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/MyActivityMapper.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/OfferMapper.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/ParcelOrderServiceImpl.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/ParcelRequestServiceImpl.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/TripMatchServiceImpl.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/TripCargoExtrasIntegrationTest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/CargoRequestServiceImplTest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/FreeTransportServiceImplTest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/ParcelOrderServiceImplTest.java

## Добавленные файлы

- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/ItemSizeFields.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/RecipientChoice.tsx
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/itemSize.ts
- /Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/item-size.css
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/DeliveryRecipientController.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ItemSize.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/DeliveryRecipient.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/ItemDimensions.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/DeliveryRecipientService.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/DeliveryRecipients.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/ItemSizes.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/main/resources/db/changelog/changes/039-delivery-size-and-recipient.sql
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/DeliveryShipmentIntegrationTest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/controller/DeliveryRecipientControllerTest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/DeliveryRecipientServiceTest.java
- /Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/ItemSizesTest.java
