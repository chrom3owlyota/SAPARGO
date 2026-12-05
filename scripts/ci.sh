#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

: "${DB_URL:?Set DB_URL to a separate test database}"
: "${DB_USERNAME:?Set DB_USERNAME}"
: "${DB_PASSWORD:?Set DB_PASSWORD}"

npm ci --prefix frontend --no-audit --no-fund
npm run test:admin-ui --prefix frontend
npm run test:notifications-ui --prefix frontend
npm run test:chat-ui --prefix frontend
npm run test:phone-ui --prefix frontend
npm run test:animal-recipient-ui --prefix frontend
npm run test:account-ui --prefix frontend
npm run test:promotion-ui --prefix frontend
npm run test:balance-ui --prefix frontend
npm run test:publication-navigation --prefix frontend
npm run build --prefix frontend
npm run test:expired-order --prefix frontend
bash mvnw -B -ntp clean verify "$@"

mkdir -p target/release
cp target/sapargo-0.0.1-SNAPSHOT.jar target/release/app.jar
(
    cd target/release
    sha256sum app.jar > app.jar.sha256
)
echo 'Build and tests passed. Artifact: target/release/app.jar'
