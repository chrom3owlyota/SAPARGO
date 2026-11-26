# Исправления всех форм создания SAPARGO

Базовый коммит: `e8b5b71a46dbe108324cddd6ea1f76fb953e2246` (`feature/242-create-redesign`, 26.11.2026).

Это дополнительный патч поверх уже установленного редизайна. Он учитывает текущий код и все шесть типов публикаций.

## Применение

Из корня SAPARGO:

```sh
git apply --check ~/Downloads/SAPARGO_creation_forms_fixes.patch
git apply ~/Downloads/SAPARGO_creation_forms_fixes.patch
cd frontend
npm run build
```

После применения перезапустите backend: Liquibase добавит необязательный столбец `parcel_orders.delivery_time`. Старые заявки без времени остаются совместимыми.

## Исправления

- Восстановлены навбар и действия пользователя на компьютере, в том числе на экране выбора публикации. На мобильных общая навигация при создании по-прежнему скрыта.
- Во всех формах есть кнопка «Назад»: на компьютере над заголовком, на мобильном над картой. Используется существующий возврат к источнику с фильтрами, параметрами и историей. Нижняя мобильная стрелка возвращает на предыдущий шаг.
- «Где могу забрать» использует тот же поиск мест с подсказками, выбором с клавиатуры и обработкой ошибок, что и маршрут. Выбранное название сохраняется в `pickupArea`.
- Для Telegram отображается только поле Telegram; при выборе звонка или WhatsApp возвращается телефон. В проверке перед отправкой также нет дублирующего телефонного блока. Существующее требование иметь телефон в профиле сохранено; если его нет, показана ссылка на заполнение профиля вместо скрытой ошибки.
- Все поля цены и бюджета имеют кнопки −/+ с шагом 50 сом, ручной ввод, поддержку запятой, нижнюю границу 0 и ограничение API по точности. Кнопки доступны также на планшетах.
- У свободного транспорта период доступности занимает всю ширину. Начало и конец разделены отступами; на компьютере находятся рядом, на мобильных друг под другом. Транспорт и цена расположены ниже.
- У пассажирской заявки звонок выбран по умолчанию, включая старые черновики без способа связи. Компактная кнопка багажа находится слева от комментария; на узких экранах блоки переносятся.
- У груза: широкий блок №2 с типом транспорта и названием груза, ряд веса и трёх размеров, грузчики, комментарий и фото рядом; ниже дата/время №3 и бюджет/связь №4. Поля перестраиваются в две и одну колонку на мобильных.
- У посылки детали вынесены на всю ширину, описание и фото стоят рядом, дата и бюджет находятся ниже. Добавлено необязательное время передачи: оно сохраняется через API, возвращается при редактировании, очищается по кнопке «Любое время» и отображается в карточках, подробностях и разделе «Мои». Дата без времени продолжает работать.
- Мобильная кнопка «Изменить» остаётся внизу карточки автомобиля на отдельной строке.

## Проверено

- `npm run build` — успешно.
- `npm run test:creation-ui` — успешно: шесть типов на RU/KY, шаги, валидация, отправка, черновики, цены, Telegram, выбор места получения, возврат, время посылки и редактирование, восстановление карты после жестов.
- `npm run test:date-ui`, `test:phone-ui`, `test:animal-recipient-ui`, `test:publication-navigation` — успешно.
- `npm run test:search-ui` — успешно при отдельном запуске. Первый параллельный запуск остановился на проверке времени восстановления прокрутки; отдельный запуск прошёл без изменения кода поиска.
- Java: `ParcelOrderServiceImplTest`, `PublicationTimeJsonTest`, `MyActivityMapperTest` — 15 тестов успешно. Проверены необязательное время, запрет прошедшего времени, очистка при редактировании, JSON `HH:mm`, совместимость даты без времени и часовой пояс Бишкека.
- Java-код и все исходники тестов скомпилированы на JDK 17. Для запуска Mockito в этой среде использовался стартовый `-javaagent` из уже установленной зависимости.

Автоматические UI-проверки используют DOM и тестовые ответы API. Ручная визуальная проверка обновлённых экранов не завершена: страница в Chrome показывает ошибку загрузки аккаунта. Проверка миграции и новый `ParcelOrderIntegrationTest` с PostgreSQL не запускались: доступ к локальному PostgreSQL в этой среде ограничен.

## Изменённые файлы

Пути в проекте после применения патча:

- `/Users/yaguzov/IdeaProjects/SAPARGO/docs/creation-redesign.md`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/check-creation-ui.mjs`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/creation-ui-checks.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/DateInput.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/Shell.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/kg.json`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/ru.json`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/orders/OrderCard.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/CreatePage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/DetailsPage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/SearchPage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/CreationFrame.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/draft.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/creation.css`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/types.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelOrderCreateRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelOrderResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/ParcelOrder.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/MyActivityMapper.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/ParcelOrderServiceImpl.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/TripMatchServiceImpl.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/ParcelOrderIntegrationTest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/controller/PublicationTimeJsonTest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/ParcelOrderServiceImplTest.java`

## Добавленные файлы

- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/resources/db/changelog/changes/038-parcel-delivery-time.sql`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/MyActivityMapperTest.java`
