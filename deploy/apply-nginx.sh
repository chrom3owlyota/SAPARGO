#!/usr/bin/env bash
set -euo pipefail

test "$(id -u)" -eq 0
test -s /etc/letsencrypt/live/sapargo-ip/fullchain.pem
test -s /etc/letsencrypt/live/sapargo-ip/privkey.pem

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
config=/etc/nginx/sites-available/sapargo
backup="${config}.backup-$(date +%Y%m%d-%H%M%S)"
test -f "$config"
cp -p "$config" "$backup"
install -m 0644 "$script_dir/nginx.conf" "$config"

if ! nginx -t; then
    cp -p "$backup" "$config"
    echo "Configuration rejected. Restored $backup" >&2
    exit 1
fi

if ! systemctl reload nginx; then
    cp -p "$backup" "$config"
    nginx -t && systemctl reload nginx
    echo "Reload failed. Restored $backup" >&2
    exit 1
fi

echo "HTTPS configuration applied. Previous configuration: $backup"
