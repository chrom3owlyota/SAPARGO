# Обновление всех форм создания публикаций SAPARGO

Базовая версия: `8c187e074e6590664c365db7db1311bf66359fc7` (`main`, 26.11.2026).

Обновлённый полный патч предназначен для свежей базы вместо прежнего патча создания поездки. Он включает экран выбора и шесть типов публикаций: поездку водителя, заявку пассажира, посылку, груз, животных и свободный транспорт.

## Применение

Из корня SAPARGO после загрузки патча:

```sh
git apply --check ~/Downloads/SAPARGO_creation_redesign_latest.patch
git apply ~/Downloads/SAPARGO_creation_redesign_latest.patch
```

## Что изменилось

- Общий интерфейс с четырьмя шагами и отдельными полями для каждого типа публикации. На компьютере блоки доступны общей формой.
- Заголовок над картой зависит от типа создаваемой публикации и режима создания, редактирования или повтора.
- На мобильных карта разворачивается кнопкой «Развернуть карту» или свайпом вниз за ручку/неинтерактивную область формы. Возврат — кнопкой снизу, свайпом вверх или Escape. Используется тот же механизм, что в поиске, с восстановлением после неполного жеста, потери захвата, отмены и изменения окна.
- Поля скрытой формы исключены из фокуса при полностью развёрнутой карте. Карта остаётся загруженной при возврате.
- Мобильная кнопка «Изменить» находится на отдельной строке внизу карточки автомобиля и занимает её доступную ширину.
- Общая мобильная навигация скрывается в создании. Верхняя стрелка возвращает к источнику входа, нижняя — к предыдущему шагу.
- Сохранены текущие проверки полей, контактов, каталогов, мест, цены посылки, бюджета и получателя животных; сценарии редактирования и повтора используют общий интерфейс.
- Исправлена повторная запись очищенного черновика после успешной публикации с фотографиями. При ошибке фотографий сохраняется ссылка на уже созданную публикацию без повторного POST.
- Отменяется отложенный перевод фокуса при выходе из формы, чтобы он не перехватывал фокус на следующей странице или у раскрытой карты.

## Проверка

Успешно выполнены сборка и проверки:

```sh
cd frontend
npm run build
npm run test:creation-ui
npm run test:search-ui
npm run test:publication-navigation
npm run test:phone-ui
npm run test:animal-recipient-ui
npm run test:date-ui
npm run test:chat-ui
```

Проверки создания покрывают все шесть типов на RU/KY, пошаговую валидацию, вместимость и опции поездки, бюджет, стоимость посылки, контактные данные, POST/PUT, повтор публикации, очистку и восстановление черновика, ошибки API и фотографий, защиту от повторной отправки и возврат через историю браузера. Проверки карты покрывают открытие без маршрута, возврат без перезагрузки карты, неполный свайп, отмену, потерю захвата, потерю фокуса окна и Escape.

Проверки выполнялись в автоматической DOM-среде с тестовыми ответами API. Ручная визуальная проверка Chrome в этой сессии не выполнялась.

## Изменённые файлы

- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/package.json`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/DateInput.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/Shell.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/kg.json`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/ru.json`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/main.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/navigation/useSearchMapPanel.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/CreatePage.tsx`

## Добавленные файлы

- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/check-creation-ui.mjs`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/creation-ui-checks.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/navigation/creationReturn.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/CreationFrame.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/creation.css`
- `/Users/yaguzov/IdeaProjects/SAPARGO/docs/creation-redesign.md`
