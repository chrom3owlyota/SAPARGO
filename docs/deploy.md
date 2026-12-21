# Сборка и выкладка

Всё делает GitHub Actions, workflow `SAPARGO CI/CD`.

## Проверки

На каждый PR и push в `main` запускается `scripts/ci.sh`: проверки интерфейса, сборка React и `mvnw clean verify` на отдельной пустой PostgreSQL. Рабочая база не трогается.

Новую проверку интерфейса нужно прописать и в `frontend/package.json`, и строкой в `scripts/ci.sh`, иначе CI упадёт.

Перед слиянием PR смотри, что зелёный `Build and tests`.

## SonarCloud

Анализ идёт сам на каждый push в main и на каждый PR в main, workflow `.github/workflows/sonar.yml`, проект `chrom3owlyota_SAPARGO`. Вручную: Actions → SonarCloud → Run workflow. Токен лежит в секретах репозитория как `SONAR_TOKEN`, без него шаг анализа пропускается. Автоанализ в настройках проекта на SonarCloud должен быть выключен, иначе анализ из CI не примут.

Workflow сначала гоняет тесты с JaCoCo и `npm run coverage --prefix frontend`, потом отправляет отчёты сканером Maven. Пути к отчётам и исключение демо-данных из дублирования лежат в `pom.xml`.

Для ручного запуска со своего форка те же шаги: `./mvnw clean verify` с тестовой PostgreSQL, `npm run coverage --prefix frontend`, потом сканер. Для CLI-сканера настройки продублированы в `sonar-project.properties`.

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

## Сервер

Демо-сервер `95.85.47.136`, 2 ГБ памяти. Поверх `compose.yaml` используется `compose.server.yaml`: приложению 1 ГБ (heap 512 МБ), PostgreSQL 512 МБ. Расход смотреть через `docker stats --no-stream`.

Приложение слушает только `127.0.0.1:18080`, снаружи его отдаёт Nginx по HTTPS (`deploy/nginx.conf`, сертификат Certbot в `/etc/letsencrypt/live/sapargo-ip/`). Применить конфиг из `/opt/sapargo` - `sudo bash deploy/apply-nginx.sh`, при ошибке он вернёт прошлый. Проверить продление - `sudo /snap/bin/certbot renew --cert-name sapargo-ip --dry-run`.

Проект Compose называется `sapargo-demo`, база и пароль в отдельных томах, профиль `mentor` с демо-данными. Cookie сессии с `Secure`, поэтому только HTTPS. Сессии лежат в PostgreSQL, выкладка никого не разлогинивает.

Имя проекта не менять и тома не удалять, в них вся история. Перед выкладкой с миграциями скрипт сам делает бэкап базы.
