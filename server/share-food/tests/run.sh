#!/usr/bin/env bash
# Prüft den Vermittler lokal gegen eine Attrappe von Open Food Facts. Es geht nichts ins Netz.
set -u
cd "$(dirname "$0")/.."
T=$(mktemp -d); trap 'kill $(jobs -p) 2>/dev/null; rm -rf "$T"' EXIT
mkdir -p "$T/data"
cat > "$T/config.php" <<PHP
<?php return ['environment'=>'test','off_user'=>'u','off_password'=>'secret-pw','salt'=>'salt-salt-salt-salt-salt-salt-salt',
 'off_base'=>'http://127.0.0.1:8991','data_dir'=>'$T/data','limit_ip_per_hour'=>6,'limit_uuid_per_day'=>4,'limit_global_per_day'=>50,'log_read_key'=>'abcdefghijklmnopqrstuvwxyz0123456789ABCD'];
PHP
export STICKPUMP_SHARE_CONFIG="$T/config.php" MOCK_LOG="$T/off.log"
php -S 127.0.0.1:8991 tests/mock-off.php >/dev/null 2>&1 &
php -S 127.0.0.1:8990 share-food.php >/dev/null 2>&1 &
php -S 127.0.0.1:8993 share-food-log.php >/dev/null 2>&1 &
sleep 1
fail=0
check() { if [ "$2" != "$3" ]; then echo "FAIL $1: erwartet '$2', erhalten '$3'"; fail=1; else echo "ok   $1"; fi; }
U=http://127.0.0.1:8990
body() { echo "{\"v\":1,\"appVersion\":\"4.8.0\",\"appUuid\":\"$1\",\"lang\":\"de\",\"confirmedFromPackage\":true,\"food\":{\"barcode\":\"$2\",\"name\":\"$3\",\"brands\":\"Ehrmann\",\"kcal\":63,\"proteinG\":11,\"carbsG\":4,\"fatG\":0.2,\"portionG\":150}}"; }
post() { curl -s -w ' %{http_code}' -H 'Content-Type: application/json' -d "$1" "${@:2}" $U; }
U1=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa; U2=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb; U3=cccccccccccccccccccccccccccccccc

r=$(curl -s -o /dev/null -w '%{http_code}' -X OPTIONS -H 'Origin: https://app.stickpump.de' $U); check "Preflight erlaubt" 204 "$r"
r=$(curl -s -o /dev/null -w '%{http_code}' -X OPTIONS -H 'Origin: https://evil.example' $U); check "Fremder Origin" 403 "$r"
r=$(curl -s -o /dev/null -w '%{http_code}' $U); check "GET verboten" 405 "$r"
r=$(curl -s -D - -o /dev/null -X OPTIONS -H 'Origin: https://app.stickpump.de' $U | grep -ci 'access-control-allow-origin: https://app.stickpump.de'); check "CORS-Header" 1 "$r"
r=$(post "$(body $U1 4337182012344 Skyr)"); check "Neu angelegt" 200 "${r##* }"; case "$r" in *'"created"'*'"photo":"none"'*) echo "ok   status created";; *) echo "FAIL created: $r"; fail=1;; esac
r=$(post "$(body $U1 4006381333931 Skyr)"); check "Schon vorhanden" 200 "${r##* }"; case "$r" in *'"exists"'*) echo "ok   status exists";; *) echo "FAIL exists: $r"; fail=1;; esac
r=$(post "$(body $U1 1234567890123 Skyr)"); check "Ungültiger Barcode" 400 "${r##* }"
r=$(post "$(body $U1 4006381333931 'x')"); check "Name zu kurz" 400 "${r##* }"
for code in 0484144626812 2000000000008 9800000000007 0400000000008; do
  r=$(post "$(body $U1 $code Skyr)"); case "$r" in *'Interner Barcode'*400) echo "ok   interner Barcode $code";; *) echo "FAIL interner Barcode $code: $r"; fail=1;; esac
done
r=$(post "$(body $U1 4337182012344 Skyr | sed 's/\"brands\":\"Ehrmann\",//')"); case "$r" in *'Hersteller fehlt'*400) echo "ok   Hersteller Pflicht (alte App)";; *) echo "FAIL ohne Hersteller: $r"; fail=1;; esac
r=$(post '{"v":1}'); check "Unvollständig" 400 "${r##* }"
r=$(curl -s -w ' %{http_code}' -H 'Content-Type: text/plain' -d x $U); check "Falscher Typ" 415 "${r##* }"
r=$(post "$(body bad 4337182012344 Skyr)"); check "Ungültige ID" 400 "${r##* }"
r=$(post "$(body $U2 4000000000013 Skyr)"); check "OFF lehnt ab" 502 "${r##* }"
# Protokoll lesen (share-food-log.php): nur mit Schlüssel, nur Zeit, Ergebnis und Barcode, neueste zuerst
L=http://127.0.0.1:8993; K='abcdefghijklmnopqrstuvwxyz0123456789ABCD'
r=$(curl -s -o /dev/null -w '%{http_code}' $L); check "Log ohne Schlüssel" 401 "$r"
r=$(curl -s -o /dev/null -w '%{http_code}' -H 'Authorization: Bearer falsch' $L); check "Log falscher Schlüssel" 401 "$r"
r=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $K" $L); check "Log nur GET" 404 "$r"
r=$(curl -s -H "Authorization: Bearer $K" "$L?limit=500"); echo "$r" | php -r '$d=json_decode(stream_get_contents(STDIN),true); $e=$d["entries"]??[]; $ok=count($e)>=2; foreach($e as $x){ if(array_keys($x)!==["t","result","barcode"]) $ok=false; } for($i=1;$i<count($e);$i++){ if($e[$i-1]["t"]<$e[$i]["t"]) $ok=false; } exit($ok?0:1);' && echo "ok   Log: drei Felder, neueste zuerst" || { echo "FAIL Log-Format: $r"; fail=1; }
case "$r" in *"$U1"*|*127.0.0.1*|*uuid*) echo "FAIL Log enthält IP oder ID"; fail=1;; *) echo "ok   Log ohne IP und ID";; esac
n=$(curl -s -H "Authorization: Bearer $K" "$L?limit=1" | php -r '$d=json_decode(stream_get_contents(STDIN),true); echo count($d["entries"]);'); check "Log limit=1" 1 "$n"
for i in $(seq 1 11); do code=$(curl -s -o /dev/null -w '%{http_code}' -H 'Authorization: Bearer x' $L); done; check "Fehlversuche begrenzt" 429 "$code"
# Geheimnis und gesalzene ID bei OFF
grep -q '"user_id":"u"' "$T/off.log" && grep -q 'secret-pw' "$T/off.log" && echo "ok   Konto wird an OFF gesendet"
grep -q "$U1" "$T/off.log" && { echo "FAIL Roh-ID an OFF gesendet"; fail=1; } || echo "ok   Installations-ID gesalzen"
grep -q 'nutriment_energy-kcal' "$T/off.log" && echo "ok   Nährwerte übergeben"
# Foto: gültiges JPEG wird an OFF weitergereicht, ungültiges abgelehnt
php -r '$im=imagecreatetruecolor(800,400); imagejpeg($im,"'$T'/p.jpg");'
PH=$(base64 -w0 "$T/p.jpg")
pbody() { php -r '$d=json_decode($argv[1],true); $d["photoJpegBase64"]=$argv[2]; $d["photoConfirmed"]=true; echo json_encode($d);' "$1" "$2"; }
r=$(post "$(pbody "$(body $U2 4337182012344 Skyr)" "$PH")"); case "$r" in *'"photo":"uploaded"'*) echo "ok   Foto hochgeladen";; *) echo "FAIL Foto: $r"; fail=1;; esac
grep -q 'IMAGE \["imgupload_nutrition"\] nutrition' "$T/off.log" && echo "ok   Foto an OFF" || { echo "FAIL kein Foto bei OFF"; fail=1; }
r=$(post "$(pbody "$(body $U2 4337182012344 Skyr)" "bm90IGEganBlZw==")"); check "Ungültiges Foto" 400 "${r##* }"
# Limit je Installations-ID (4/Tag): U3 darf 4 mal, dann 429
for i in 1 2 3 4; do post "$(body $U3 4337182012344 Skyr)" >/dev/null; done
r=$(post "$(body $U3 4337182012344 Skyr)"); check "Limit je ID" 429 "${r##* }"
# Abschalter
touch "$T/data/DISABLED"; r=$(post "$(body $U2 4337182012344 Skyr)"); check "Abschalter" 503 "${r##* }"; case "$r" in *'"reason":"switched_off"'*) echo "ok   abgeschaltet erkennbar";; *) echo "FAIL reason: $r"; fail=1;; esac
# Konfiguration fehlt: unterscheidbar von "abgeschaltet", ohne Pfade in der Antwort
kill %2 2>/dev/null; sleep 0.3
HOME=$T/nohome STICKPUMP_SHARE_CONFIG=$T/nope.php php -S 127.0.0.1:8992 share-food.php >/dev/null 2>&1 &
sleep 1; r=$(curl -s -w ' %{http_code}' -H 'Content-Type: application/json' -d '{"v":1}' http://127.0.0.1:8992)
case "$r" in *'"reason":"config_not_found"'*503) echo "ok   fehlende Konfiguration erkennbar";; *) echo "FAIL ohne Config: $r"; fail=1;; esac
case "$r" in */*home*|*"$T"*) echo "FAIL Pfad in Antwort"; fail=1;; esac
cat > "$T/config-nokey.php" <<PHP
<?php return ['environment'=>'test','off_user'=>'u','off_password'=>'p','salt'=>'salt-salt-salt-salt-salt-salt-salt','data_dir'=>'$T/data'];
PHP
STICKPUMP_SHARE_CONFIG="$T/config-nokey.php" php -S 127.0.0.1:8994 share-food-log.php >/dev/null 2>&1 &
sleep 1; r=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $K" http://127.0.0.1:8994); check "Ohne Schlüssel in der Konfiguration: 404" 404 "$r"
exit $fail
