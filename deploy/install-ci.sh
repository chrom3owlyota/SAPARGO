#!/usr/bin/env bash
# Run once on the server under yan, using the existing personal SSH connection.
set -euo pipefail
cd "$(dirname "$0")"
test "$(id -un)" = yan
sudo -n true
test -f ci-deploy.pub
ssh-keygen -lf ci-deploy.pub
read -r key_type key_value key_comment < ci-deploy.pub
[[ "$key_type" = ssh-ed25519 && "$key_value" =~ ^[A-Za-z0-9+/=]+$ ]]

sudo -n install -d -m 755 /usr/local/lib/sapargo-ci
sudo -n install -m 755 server-release.sh /usr/local/lib/sapargo-ci/server-release.sh
sudo -n install -m 644 read-release.py Dockerfile.release /usr/local/lib/sapargo-ci/

mkdir -p "$HOME/.ssh"
chmod 700 "$HOME/.ssh"
touch "$HOME/.ssh/authorized_keys"
chmod 600 "$HOME/.ssh/authorized_keys"
entry="restrict,command=\"/usr/local/lib/sapargo-ci/server-release.sh --ssh\" ssh-ed25519 $key_value sapargo-github-actions"
if grep -Fq -- "$key_value" "$HOME/.ssh/authorized_keys"; then
    grep -Fxq -- "$entry" "$HOME/.ssh/authorized_keys" || {
        echo 'This key already has another rule. Existing access was not changed.' >&2
        exit 1
    }
else
    printf '\n%s\n' "$entry" >> "$HOME/.ssh/authorized_keys"
fi
/usr/local/lib/sapargo-ci/server-release.sh check
echo 'CI_SERVER_SETUP_OK'
