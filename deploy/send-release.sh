#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

: "${SAPARGO_DEPLOY_KEY:?Missing SAPARGO_DEPLOY_KEY secret}"
: "${SAPARGO_KNOWN_HOSTS:?Missing SAPARGO_KNOWN_HOSTS secret}"
: "${SAPARGO_SSH_HOST:?Missing SAPARGO_SSH_HOST variable}"
: "${SAPARGO_SSH_USER:?Missing SAPARGO_SSH_USER variable}"
: "${RELEASE_SHA:?Missing RELEASE_SHA}"
[[ "$RELEASE_SHA" =~ ^[0-9a-f]{40}$ ]] || { echo 'Invalid commit SHA' >&2; exit 1; }
[[ "$SAPARGO_SSH_HOST" =~ ^[a-zA-Z0-9.-]+$ ]] || exit 1
[[ "$SAPARGO_SSH_USER" =~ ^[a-z_][a-z0-9_-]*$ ]] || exit 1

umask 077
ssh_dir=$(mktemp -d)
trap 'rm -rf -- "$ssh_dir"' EXIT
printf '%s\n' "$SAPARGO_DEPLOY_KEY" > "$ssh_dir/key"
printf '%s\n' "$SAPARGO_KNOWN_HOSTS" > "$ssh_dir/known_hosts"
unset SAPARGO_DEPLOY_KEY SAPARGO_KNOWN_HOSTS

(cd target/release && sha256sum -c app.jar.sha256)
tar -C target/release -cf - app.jar app.jar.sha256 |
    ssh -T -i "$ssh_dir/key" -o IdentitiesOnly=yes -o BatchMode=yes \
        -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$ssh_dir/known_hosts" \
        -o ConnectTimeout=15 -o ServerAliveInterval=15 -o ServerAliveCountMax=4 \
        "$SAPARGO_SSH_USER@$SAPARGO_SSH_HOST" "deploy $RELEASE_SHA"
