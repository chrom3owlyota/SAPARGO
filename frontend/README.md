# React frontend

Исходники находятся в `src`, сборка в `dist`. Maven и Docker используют одну React-сборку. Отдельного рабочего интерфейса на старых HTML/JS больше нет.

- [Установка, запуск из IDEA и PowerShell, сборка](../README.md#требования-для-запуска-без-docker).
- [Подключение новых функций](../docs/frontend-connections.md).
- [Структура проекта](../docs/structure.md).

Команды из корня репозитория:

```powershell
npm.cmd ci --prefix frontend
npm.cmd run dev --prefix frontend
```

Spring должен работать на порту 8080. Vite открывается на `http://127.0.0.1:5173` и передаёт `/api` в Spring.

```powershell
npm.cmd run format:check --prefix frontend
npm.cmd run check --prefix frontend
npm.cmd run build --prefix frontend
```

`build` проверяет TypeScript, собирает файлы и создаёт HTML-страницы для прямых ссылок. `dist` не коммитится. Шрифты хранятся локально в `src/assets/fonts`, их лицензии лежат рядом.

Проверки регистрации, личных данных, смены и восстановления пароля (из корня, macOS/Linux):

```bash
npm run test:account-ui --prefix frontend
```

Они используют действующие серверные правила и общий справочник телефонов, проверяют RU/KY и сохранение введённых значений при ошибках. Команда включена в `scripts/ci.sh`.
