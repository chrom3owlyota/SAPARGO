#!/usr/bin/env bash
set -euo pipefail
umask 077

# The CI key can only call this installed script. It cannot select paths or run a shell.
if [ "${1:-}" = --ssh ]; then
    if [[ "${SSH_ORIGINAL_COMMAND:-}" =~ ^deploy\ ([0-9a-f]{40})$ ]]; then
        set -- deploy "${BASH_REMATCH[1]}"
    elif [ "${SSH_ORIGINAL_COMMAND:-}" = check ]; then
        set -- check
    else
        echo 'Only check and deploy <commit SHA> are allowed.' >&2
        exit 1
    fi
    unset SAPARGO_APP_DIR SAPARGO_BACKUP_DIR SAPARGO_DEPLOY_FILES SAPARGO_SITE_URL
fi

app_dir=${SAPARGO_APP_DIR:-/opt/sapargo}
backup_root=${SAPARGO_BACKUP_DIR:-/home/yan/sapargo-backups}
deploy_files=${SAPARGO_DEPLOY_FILES:-/usr/local/lib/sapargo-ci}
site_url=${SAPARGO_SITE_URL:-https://95.85.47.136}
mode=${1:-}
sudo -n true
cd "$app_dir"
test -f compose.yaml
test -f compose.server.yaml
sudo -n test -s .env
compose() { sudo -n docker compose -f compose.yaml -f compose.server.yaml "$@"; }

if [ "$mode" = check ]; then
    test -r "$deploy_files/Dockerfile.release"
    test -r "$deploy_files/read-release.py"
    compose ps -q app | grep -q .
    echo 'CI_DEPLOY_ACCESS_OK'
    exit 0
fi

# Both CI and manual recovery use the same lock.
exec 9>"$HOME/.sapargo-release.lock"
flock -w 300 9

check_application() {
    local app_id
    app_id=$(compose ps -q app) || return 1
    test -n "$app_id" || return 1
    test "$(sudo -n docker inspect --format '{{.Config.Image}}' "$app_id")" = "$1" || return 1
    test "$(sudo -n docker inspect --format '{{.State.Health.Status}}' "$app_id")" = healthy || return 1
    for url in "$site_url/" "$site_url/swagger-ui/index.html" http://127.0.0.1:18080/v3/api-docs; do
        test "$(curl -fsS --max-time 20 -o /dev/null -w '%{http_code}' "$url")" = 200 || return 1
    done
    test "$(curl -sS --max-time 20 -o /dev/null -w '%{http_code}' http://127.0.0.1:18080/api/admin/users)" = 401 || return 1
}

if [ "$mode" = rollback ]; then
    backup=$(sudo -n cat .last-release-backup)
    [[ "$backup" = "$backup_root"/ci-* ]] || { echo 'Invalid recovery path' >&2; exit 1; }
    sudo -n test -s "$backup/env.before"
    previous_image=$(cat "$backup/previous-image")
    sudo -n docker image inspect "$previous_image" >/dev/null
    sudo -n install -m 600 "$backup/env.before" .env
    compose up -d --no-deps --no-build --wait --wait-timeout 180 app
    check_application "$previous_image"
    echo "ROLLBACK_OK $previous_image"
    exit 0
fi

sha=${2:-}
[[ "$mode" = deploy && "$sha" =~ ^[0-9a-f]{40}$ ]] || {
    echo 'Usage: server-release.sh check | deploy <40-character SHA> | rollback' >&2
    exit 1
}

stage=$(mktemp -d)
changed=0
backup=
finish() {
    local code=$?
    trap - EXIT
    if [ "$code" -ne 0 ] && [ "$changed" -eq 1 ]; then
        echo 'Deployment failed. Restoring the previous application.' >&2
        if sudo -n install -m 600 "$backup/env.before" .env &&
            compose up -d --no-deps --no-build --wait --wait-timeout 180 app &&
            check_application "$previous_image"; then
            echo "ROLLBACK_OK $previous_image"
        else
            echo "ROLLBACK_FAILED. Check the application manually. Backup: $backup" >&2
        fi
    fi
    rm -rf -- "$stage"
    exit "$code"
}
trap finish EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP

# A bad upload must not fill the server disk before validation.
head -c 314572801 > "$stage/release.tar"
jar_hash=$(python3 "$deploy_files/read-release.py" "$stage/release.tar" "$stage")
new_image="sapargo:$sha"
app_id=$(compose ps -q app)
test -n "$app_id"
previous_image=$(sudo -n docker inspect --format '{{.Config.Image}}' "$app_id")
[[ "$previous_image" =~ ^sapargo:[a-zA-Z0-9._-]+$ ]]
test "$(sudo -n docker inspect --format '{{.State.Health.Status}}' "$app_id")" = healthy
test "$(sudo -n grep -c '^SAPARGO_IMAGE=' .env)" -eq 1

if [ "$previous_image" = "$new_image" ]; then
    running_hash=$(sudo -n docker exec "$app_id" sha256sum /app/app.jar)
    test "${running_hash%% *}" = "$jar_hash"
    check_application "$new_image"
    echo "DEPLOY_ALREADY_CURRENT $sha"
    exit 0
fi

# The runtime image starts from Java, never from the previous application image.
cp "$deploy_files/Dockerfile.release" "$stage/Dockerfile"
printf '*\n!Dockerfile\n!app.jar\n' > "$stage/.dockerignore"
sudo -n docker build --label "org.opencontainers.image.revision=$sha" -t "$new_image" "$stage"

mkdir -p "$backup_root"
backup=$(mktemp -d "$backup_root/ci-$(date -u +%Y%m%dT%H%M%SZ)-${sha:0:8}-XXXXXX")
sudo -n install -m 600 .env "$backup/env.before"
printf '%s\n' "$previous_image" > "$backup/previous-image"
compose exec -T db pg_dump -U sapargo -d sapargo -Fc > "$backup/database.dump"
test -s "$backup/database.dump"
compose exec -T db pg_restore --list < "$backup/database.dump" > "$backup/database.contents.txt"
printf '%s\n' "$backup" > "$stage/last-release-backup"
sudo -n install -m 600 "$stage/last-release-backup" .last-release-backup

changed=1
sudo -n sed -i "s|^SAPARGO_IMAGE=.*|SAPARGO_IMAGE=$new_image|" .env
compose up -d --no-deps --no-build --wait --wait-timeout 180 app
app_id=$(compose ps -q app)
test "$(sudo -n docker inspect --format '{{.Config.Image}}' "$app_id")" = "$new_image"
running_hash=$(sudo -n docker exec "$app_id" sha256sum /app/app.jar)
test "${running_hash%% *}" = "$jar_hash"
check_application "$new_image"
changed=0

# Keep the running version and one immediate predecessor; never remove volumes or backups.
while read -r image; do
    if [[ "$image" = sapargo:* && "$image" != *'<none>'* &&
          "$image" != "$new_image" && "$image" != "$previous_image" ]]; then
        sudo -n docker image rm "$image" || echo "Image retained: $image"
    fi
done < <(sudo -n docker image ls sapargo --format '{{.Repository}}:{{.Tag}}')
echo "DEPLOY_OK $sha"
echo "Backup: $backup"
