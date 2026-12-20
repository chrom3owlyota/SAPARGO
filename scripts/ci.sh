#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

: "${DB_URL:?Set DB_URL to a separate test database}"
: "${DB_USERNAME:?Set DB_USERNAME}"
: "${DB_PASSWORD:?Set DB_PASSWORD}"

npm ci --prefix frontend --no-audit --no-fund
for check in $(node -p "Object.keys(require('./frontend/package.json').scripts).filter((name) => name.startsWith('test:')).join(' ')"); do
    if ! grep -q "^npm run $check --prefix frontend" scripts/ci.sh; then
        echo "Frontend check $check is not listed in scripts/ci.sh" >&2
        exit 1
    fi
done
npm run test:admin-ui --prefix frontend
npm run test:notifications-ui --prefix frontend
npm run test:chat-ui --prefix frontend
npm run test:phone-ui --prefix frontend
npm run test:animal-recipient-ui --prefix frontend
npm run test:account-ui --prefix frontend
npm run test:promotion-ui --prefix frontend
npm run test:balance-ui --prefix frontend
npm run test:balance-history --prefix frontend
npm run test:publication-navigation --prefix frontend
npm run test:search-ui --prefix frontend
npm run test:date-ui --prefix frontend
npm run test:offer-hints --prefix frontend
npm run test:profile-return --prefix frontend
npm run test:route-map --prefix frontend
npm run test:vehicle-profile --prefix frontend
npm run test:admin-balance-owner --prefix frontend
npm run test:balance-notice --prefix frontend
npm run test:creation-ui --prefix frontend
npm run test:role-settings --prefix frontend
npm run test:home-discover --prefix frontend
npm run test:vehicle-color --prefix frontend
npm run test:chat-read --prefix frontend
npm run test:profile-hero --prefix frontend
npm run test:place-types --prefix frontend
npm run test:service-vehicle-catalog --prefix frontend
npm run test:english-language --prefix frontend
npm run test:favorites-page --prefix frontend
npm run test:date-limit --prefix frontend
npm run test:my-scroll-return --prefix frontend
npm run build --prefix frontend
npm run test:expired-order --prefix frontend
npm run test:complaint-review --prefix frontend
bash mvnw -B -ntp clean verify "$@"

mkdir -p target/release
cp target/sapargo-0.0.1-SNAPSHOT.jar target/release/app.jar
(
    cd target/release
    sha256sum app.jar > app.jar.sha256
)
echo 'Build and tests passed. Artifact: target/release/app.jar'