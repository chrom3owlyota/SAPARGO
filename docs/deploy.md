# Сборка и выкладка

Всё делает GitHub Actions, workflow `SAPARGO CI/CD`.

## Проверки

На каждый PR и push в `main` запускается `scripts/ci.sh`: проверки интерфейса, сборка React и `mvnw clean verify` на отдельной пустой PostgreSQL. Рабочая база не трогается.

Новую проверку интерфейса нужно прописать и в `frontend/package.json`, и строкой в `scripts/ci.sh`, иначе CI упадёт.

Перед слиянием PR смотри, что зелёный `Build and tests`.

## Выкладка

После зелёной сборки `main` готовый `app.jar` уходит на сервер. Там скрипт делает бэкап `.env` и базы, перезапускает приложение и проверяет, что сайт, Swagger и защита админки работают. Если нет, возвращает прошлую версию.

В логе запуска: `DEPLOY_OK` - выложено, `ROLLBACK_OK` - была ошибка и вернули прошлую версию, `ROLLBACK_FAILED` - откат не прошёл, надо поднимать руками.

Выложить `main` ещё раз: Actions - SAPARGO CI/CD - Run workflow, галочка `Deploy main after successful checks`.

Откатить вручную на сервере:

```bash
/usr/local/lib/sapargo-ci/server-release.sh rollback
```

Откатывается только приложение, база остаётся как есть. Поэтому миграции должны работать и со старой версией приложения.

## Если упало

Открой запуск в Actions и смотри первый красный шаг. `test:search-ui` иногда падает сам по себе, тогда просто перезапусти упавший job.

Логи приложения на сервере:

```bash
cd /opt/sapargo
sudo -n docker compose -f compose.yaml -f compose.server.yaml logs --tail=100 app
```

## Настройка с нуля

Один раз запускается `deploy/setup-ci.ps1`: он создаёт ключ для CI и кладёт его в секреты репозитория и на сервер. Выкладку можно поставить на паузу переменной репозитория `SAPARGO_DEPLOY_ENABLED=false`.
