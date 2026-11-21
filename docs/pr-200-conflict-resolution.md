# Разрешение конфликтов PR #200

Дата проверки: 21 ноября 2026 года.

В ветку `feature/184-promotion-payments` объединён `main`. Проверены исходные коммиты `38f086ab7aaaa0eaf4631fe2b82bdcaccffdda97` и `7308405d9685f9c26f6e3088fe1b9e6d0b22071f`.

## Результат объединения

- Разрешены 12 конфликтных участков в шести файлах. В балансе сохранены ссылки на услуги и новый заголовок записи; журнал действий использует группы из main с двумя событиями продвижения.
- Сохранены фильтры и оформление новой админки, карточка продвижения по прямому ID, история оплаты и отключение с обязательной причиной.
- Контроллер, сервис и репозиторий используют согласованный тип фильтра PromotionStatus. Блокировка заявки при оплате сохранена. Доступны четыре состояния: AWAITING_PAYMENT, ACTIVE, EXPIRED, DISABLED.
- Сохранены автоматическая активация, единичная и групповая оплата, транзакции и защита повторов. Старый endpoint ручной активации удалён.
- Добавлены названия группы и подписи событий RU/KY. В окне оплаты сохранены последние изменения ручного ввода и удаления служебных кнопок и сообщений.
- Обновлены Swagger-описания и примеры новых запросов, исправлен автоматически объединённый тест, который вызывал старую ручную активацию.
- Проверки продвижения и возврата из карточек включены в scripts/ci.sh.

## Выполненные проверки

| Проверка                                        | Результат                                                                                                 |
| ----------------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| npm run build                                   | TypeScript и Vite прошли                                                                                  |
| Семь наборов проверок frontend                  | admin-ui, chat-ui, phone-ui, animal-recipient-ui, account-ui, promotion-ui, publication-navigation прошли |
| Maven: Promotion*Test и OpenApiIntegrationTest  | 56 тестов, без ошибок и пропусков                                                                         |
| Maven clean verify на отдельной PostgreSQL 18.6 | 763 теста, 0 failures, 0 errors, 0 skipped; JAR собран                                                    |
| Содержимое JAR                                  | index.html и собранные assets/react присутствуют                                                          |
| Форматирование изменённых frontend-файлов       | Prettier прошёл                                                                                           |
| Скрипты выпуска                                 | Проверка синтаксиса Bash прошла; четыре проверки архива выпуска прошли на Python 3.11                     |
| Конфликтные маркеры и индекс Git                | Маркеров и неразрешённых файлов не осталось                                                               |

PostgreSQL-база создана отдельно для этого прогона и удалена после проверки. Проверки Linux-скриптов серверного выпуска выполняются в GitHub Actions; локально на macOS отсутствует flock. Применённые миграции не редактировались.

## Файлы разрешения конфликтов и сопутствующих исправлений

Полные пути ниже указаны для проекта `/Users/yaguzov/IdeaProjects/SAPARGO`.

1. `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/Balances.tsx`
2. `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/AdminPage.tsx`
3. `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/promotions/PromotionPanels.tsx`
4. `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/ru.json`
5. `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/i18n/kg.json`
6. `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/admin-ui-checks.tsx`
7. `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/PromotionController.java`
8. `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/repository/PromotionRepository.java`
9. `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/PromotionService.java`
10. `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/enums/PromotionStatus.java`
11. `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/resources/openapi/fields.properties`
12. `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/resources/openapi/request-examples.json`
13. `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/PromotionIntegrationTest.java`
14. `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/OpenApiIntegrationTest.java`
15. `/Users/yaguzov/IdeaProjects/SAPARGO/scripts/ci.sh`
16. `/Users/yaguzov/IdeaProjects/SAPARGO/docs/pr-200-conflict-resolution.md`

## Остальные файлы, вошедшие из main

- `/Users/yaguzov/IdeaProjects/SAPARGO/.github/workflows/ci.yml`
- `/Users/yaguzov/IdeaProjects/SAPARGO/docs/api.md`
- `/Users/yaguzov/IdeaProjects/SAPARGO/docs/ci-cd.md`
- `/Users/yaguzov/IdeaProjects/SAPARGO/docs/maps.md`
- `/Users/yaguzov/IdeaProjects/SAPARGO/docs/search.md`
- `/Users/yaguzov/IdeaProjects/SAPARGO/docs/swagger.md`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/account-ui-checks.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/check-account-ui.mjs`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/scripts/publication-navigation-checks.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/ActionRows.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/AdminDate.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/CancellationReviews.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/Catalogs.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/Commissions.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/DateFilter.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/OrderDetails.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/RecordHeading.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/RestrictionTerm.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/Reviews.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/Statistics.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/UserDetails.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/Workspace.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/filterStrip.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/admin/workspace.css`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/complaints/ComplaintDetails.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/DateInput.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/components/Shell.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/free-transport/Details.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/icon-paths.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/CreatePage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/DetailsPage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/HomePage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/MyPage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/ProfilePage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/pages/SearchPage.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/OfferActions.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/actions.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/publications/draft.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/session.tsx`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/publication-form.css`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/styles/react.css`
- `/Users/yaguzov/IdeaProjects/SAPARGO/frontend/src/types.ts`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/config/OpenApiConfig.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/config/OpenApiDetails.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AccountController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AccountRulesController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminActionController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminBalanceController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminCancellationReviewController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminCatalogController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminChatController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminComplaintController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminListingController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminOrderController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminRestrictionController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminReviewController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminStatisticsController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AdminUserController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AnimalRecipientController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AnimalRequestController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/AuthController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/CargoOfferController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/CargoRequestController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/CatalogController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/ChatController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/CommissionController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/ComplaintController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/CsrfController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/DriverBalanceController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/FavoriteController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/FreeTransportController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/FreeTransportRequestController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/MapController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/MyActivityController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/NotificationController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/OrderHistoryController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/ParcelOfferController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/ParcelOrderController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/ParcelRequestController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/PassengerRequestController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/PasswordResetController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/PhoneCountryController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/PhotoController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/PopularDirectionsController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/ReviewController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/RideOfferController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/RideRequestController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/TripController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/TripMatchController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/controller/UserController.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/AccountRulesResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/AdminActionResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/AdminBalanceOperationResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/AdminDriverBalanceResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/AdminDriverBalanceRow.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/AdminOrderSummaryResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ApiErrorResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/BalanceAdjustmentRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/BalanceTopUpRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/CargoOfferResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/CargoRequestCreateRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/CargoRequestResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ChatMessageSendRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/CommissionSettingRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/CsrfResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/DriverBalanceResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/FreeTransportResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/LanguageUpdateRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/LocationRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/NameUpdateRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/NotificationResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/OrderConditionsResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelOfferResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelOrderResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/ParcelRequestResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/PasswordChangeRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/PasswordResetCheckRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/PasswordResetConfirmRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/PasswordResetRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/PhoneUpdateRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/PublicVehicleResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/RegisterRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/RideOfferResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/RideRequestResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/SeatsUpdateRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/TripCreateRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/dto/TripResponse.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/CargoRequest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/models/enums/CargoSort.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/CargoRequestServiceImpl.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/CargoSize.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/FreeTransportServiceImpl.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/MapServiceImpl.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/PublicationService.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/java/kg/attractor/sapargo/service/impl/TripMatchServiceImpl.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/resources/application.yaml`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/resources/db/changelog/changes/034-cargo-dimensions.sql`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/main/resources/openapi/parameters.properties`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/FreeTransportIntegrationTest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/TripCargoExtrasIntegrationTest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/controller/CargoRequestControllerTest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/controller/CargoRequestSecurityTest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/CargoRequestServiceImplTest.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/MapServiceImplTests.java`
- `/Users/yaguzov/IdeaProjects/SAPARGO/src/test/java/kg/attractor/sapargo/service/impl/PlaceSuggestionsTest.java`
