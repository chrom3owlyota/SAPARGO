# React frontend

Рабочая ветка переноса: `feature/81-react-ui`. Основной интерфейс пока остаётся в `feature/75-mobile-ui`.

## Локальный запуск

Нужны Node.js 24, Java 17 и PostgreSQL с настройками проекта.

```powershell
npm.cmd ci --prefix frontend
npm.cmd run dev --prefix frontend
```

Spring запускается отдельно на порту 8080. React открывается на `http://127.0.0.1:5173`, запросы `/api` идут через прокси Vite к Spring. Используйте один адрес вкладки, чтобы сессия и CSRF работали вместе.

## Сборка

```powershell
npm.cmd run build --prefix frontend
.\mvnw.cmd -Preact clean package
```

Профиль `react` включает `frontend/dist` в JAR вместо старых страниц. Перед Maven нужно собрать фронт. `clean` убирает ресурсы предыдущей сборки. Без профиля Maven пока собирает старый интерфейс для сравнения.

Dockerfile собирает React отдельным этапом и кладёт результат в Spring JAR. В работающем контейнере нужен только Java runtime. PostgreSQL остаётся отдельным контейнером; Node на сервере не нужен.

## Проверки

```powershell
npm.cmd run check --prefix frontend
npm.cmd run format:check --prefix frontend
cd frontend
npx.cmd playwright install chromium
npm.cmd test
```

Браузерные тесты запускают production-сборку с контролируемыми ответами API. Они проверяют переходы, вход, формы, сохранение черновиков и ширины 360/1280 px. Они не заменяют проверку полного заказа с настоящей БД.

## Структура

- `src/pages`: страницы и маршруты.
- `src/components`: общие поля, окна подтверждения, карта, профиль и отзывы.
- `src/publications`, `src/free-transport`, `src/orders`: публикации, запросы и история.
- `src/api.ts`: HTTP, сессия и CSRF.
- `src/session.tsx`: текущий пользователь и режим клиента/водителя.
- `src/i18n`: русский и кыргызский переводы.
- `src/styles`, `src/assets`: оформление и локальные шрифты.

Фотографии пока имеют только локальный предпросмотр. Уведомления, избранное, восстановление пароля, перевозка животных и администрирование ожидают соответствующие API. Интерфейс показывает это явно и не имитирует успешное сохранение.
