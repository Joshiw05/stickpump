#!/usr/bin/env bash
# Prüft den Download-Zähler mit dem eingebauten PHP-Server. Braucht php und curl.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); tmp=$(mktemp -d); mkdir "$tmp/public_html" "$tmp/stickpump-private"
cp "$here/download.php" "$tmp/public_html/"
# Alle Aufrufe kommen von 127.0.0.1, andere Adressen setzt dieser Router.
echo '<?php if (isset($_SERVER["HTTP_X_IP"])) $_SERVER["REMOTE_ADDR"] = $_SERVER["HTTP_X_IP"]; return false;' > "$tmp/router.php"
php -S 127.0.0.1:8765 -t "$tmp/public_html" "$tmp/router.php" >"$tmp/log" 2>&1 & pid=$!
trap 'kill $pid; rm -rf "$tmp"' EXIT
sleep 1
url=http://127.0.0.1:8765/download.php
get() { curl -s -o /dev/null -w '%{http_code} %{redirect_url}' -A "${2:-Mozilla/5.0}" -H "X-Ip: $1" "$url"; }
expect() { got=$(curl -s "$url?count"); [ "$got" = "{\"total\":$1}" ] || { echo "erwartet $1, bekommen $got"; exit 1; }; }
expect 0
[ "$(get 1.2.3.4)" = "302 https://github.com/Joshiw05/stickpump/releases/latest/download/Stickpump.apk" ] || { echo "keine Weiterleitung"; exit 1; }
get 1.2.3.4 >/dev/null; expect 1
get 1.2.3.5 >/dev/null; expect 2
get 9.9.9.9 Googlebot >/dev/null; curl -sI -H 'X-Ip: 8.8.8.8' "$url" >/dev/null; expect 2
get 2001:db8:1:2::1 >/dev/null; get 2001:db8:1:2:aaaa::9 >/dev/null; expect 3
grep -q '1\.2\.3\.4' "$tmp/stickpump-private/download-counter/downloads.txt" && { echo "Adresse im Klartext"; exit 1; }
rm -r "$tmp/stickpump-private"
[[ "$(get 7.7.7.7)" = 302* ]] || { echo "ohne Speicher keine Weiterleitung"; exit 1; }
echo OK
