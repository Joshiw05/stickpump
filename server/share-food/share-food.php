<?php
declare(strict_types=1);

/**
 * Vermittler "Lebensmittel teilen": nimmt ein neues Produkt mit Barcode aus der Stickpump-App an und trägt es bei
 * Open Food Facts ein. Die Zugangsdaten liegen nur in der Konfigurationsdatei außerhalb von public_html.
 * Vertrag und Einrichtung: README.md.
 */

require __DIR__ . '/share-food-lib.php';

function reply(int $code, string $status, string $message, ?string $reason = null): never
{
    http_response_code($code);
    // $reason (z. B. config_not_found) hilft bei der Einrichtung und enthält nie Pfade oder Zugangsdaten.
    echo json_encode($reason === null ? ['status' => $status, 'message' => $message] : ['status' => $status, 'reason' => $reason, 'message' => $message], JSON_UNESCAPED_UNICODE);
    exit;
}

/** Ruft Open Food Facts auf. Gibt [HTTP-Code, dekodierte JSON-Antwort|null] zurück, bei Netzfehler [0, null]. */
function off_call(array $cfg, string $method, string $path, ?array $fields = null, bool $multipart = false): array
{
    // 'off_base' gibt es nur für lokale Tests mit einem Attrappen-Server (tests/run.sh), nie in der Produktion.
    $base = $cfg['off_base'] ?? ($cfg['environment'] === 'live' ? 'https://world.openfoodfacts.org' : 'https://world.openfoodfacts.net');
    $ch = curl_init($base . $path);
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_TIMEOUT => 12,
        CURLOPT_CONNECTTIMEOUT => 5,
        CURLOPT_PROTOCOLS => isset($cfg['off_base']) ? (CURLPROTO_HTTP | CURLPROTO_HTTPS) : CURLPROTO_HTTPS,
        CURLOPT_USERAGENT => 'Stickpump/1.0 (+https://stickpump.de)',
    ]);
    if ($cfg['environment'] !== 'live' && !isset($cfg['off_base'])) {
        curl_setopt($ch, CURLOPT_USERPWD, 'off:off'); // Basic-Auth des Testservers
    }
    if ($method === 'POST') {
        curl_setopt($ch, CURLOPT_POST, true);
        curl_setopt($ch, CURLOPT_POSTFIELDS, $multipart ? ($fields ?? []) : http_build_query($fields ?? []));
    }
    $body = curl_exec($ch);
    $code = (int) curl_getinfo($ch, CURLINFO_RESPONSE_CODE);
    curl_close($ch);
    if ($body === false) {
        return [0, null];
    }
    $json = json_decode((string) $body, true);
    return [$code, is_array($json) ? $json : null];
}

function log_line(string $dir, string $line): void
{
    $file = $dir . '/log.txt';
    if (is_file($file) && filesize($file) > 200_000) {
        @rename($file, $file . '.old');
    }
    @file_put_contents($file, gmdate('c') . ' ' . $line . "\n", FILE_APPEND | LOCK_EX);
}

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store');

// Die Konfiguration liegt außerhalb des Webordners. Bei Hetzner zeigt __DIR__ oft auf den echten Pfad hinter einem
// Link (z. B. /usr/www/users/<name>/api), das Home-Verzeichnis ist dann über DOCUMENT_ROOT oder HOME zu finden.
$found = find_config_file(share_config_candidates());
if ($found['file'] === null) {
    reply(503, 'disabled', 'Teilen ist gerade nicht eingerichtet.', $found['reason']);
}
$configFile = $found['file'];
try {
    $cfg = require $configFile;
} catch (Throwable $e) {
    $cfg = null;
}
if (!is_array($cfg)) {
    reply(503, 'disabled', 'Die Einrichtung von Teilen ist fehlerhaft.', 'config_invalid');
}
$cfg += [
    'enabled' => true, 'environment' => 'test', 'allowed_origins' => ['https://app.stickpump.de'],
    'limit_ip_per_hour' => 10, 'limit_uuid_per_day' => 20, 'limit_global_per_day' => 200,
    'data_dir' => dirname($configFile) . '/share-food-data',
];

// CORS: nur die eigene PWA. Die Android- und iOS-App senden keinen Origin-Header.
$origin = $_SERVER['HTTP_ORIGIN'] ?? null;
if ($origin !== null) {
    if (!in_array($origin, $cfg['allowed_origins'], true)) {
        reply(403, 'rejected', 'Herkunft nicht erlaubt.');
    }
    header('Access-Control-Allow-Origin: ' . $origin);
    header('Vary: Origin');
    header('Access-Control-Allow-Methods: POST, OPTIONS');
    header('Access-Control-Allow-Headers: Content-Type');
    header('Access-Control-Max-Age: 86400');
}
if (($_SERVER['REQUEST_METHOD'] ?? '') === 'OPTIONS') {
    http_response_code(204);
    exit;
}
if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    header('Allow: POST, OPTIONS');
    reply(405, 'rejected', 'Nur POST ist erlaubt.');
}

// Abschalter: enabled=false in der Konfiguration oder eine Datei DISABLED im Datenordner.
$dataDir = (string) $cfg['data_dir'];
if (!$cfg['enabled'] || is_file($dataDir . '/DISABLED')) {
    reply(503, 'disabled', 'Teilen ist gerade nicht verfügbar. Bitte später erneut senden.', 'switched_off');
}

if (!str_starts_with(strtolower($_SERVER['CONTENT_TYPE'] ?? ''), 'application/json')) {
    reply(415, 'rejected', 'Erwartet wird JSON.');
}
// Ohne Foto reichen 4 KB, mit Foto (Base64 eines JPEG bis 1 MB) 1,5 MB.
$raw = file_get_contents('php://input', false, null, 0, 1_500_001);
if ($raw === false || strlen($raw) > 1_500_000 || (strlen($raw) > 4096 && !str_contains($raw, '"photoJpegBase64"'))) {
    reply(413, 'rejected', 'Die Anfrage ist zu groß.');
}
[$problem, $data] = validate_request(json_decode($raw, true, 8));
if ($problem !== null) {
    reply(400, 'rejected', $problem);
}

$now = time();
$ip = $_SERVER['REMOTE_ADDR'] ?? '?';
$rl = $dataDir . '/rl';
if (random_int(1, 50) === 1) {
    rate_cleanup($rl, $now);
}
// Reihenfolge: erst die engen Limits, zuletzt das globale. Sonst verbrauchen abgelehnte Anfragen eines Absenders das Tageslimit aller.
if (!rate_hit($rl, 'i' . $ip . $cfg['salt'], 3600, (int) $cfg['limit_ip_per_hour'], $now)
    || !rate_hit($rl, 'u' . $data['uuid'] . $cfg['salt'], 86400, (int) $cfg['limit_uuid_per_day'], $now)
    || !rate_hit($rl, 'g' . gmdate('Ymd'), 86400, (int) $cfg['limit_global_per_day'], $now)) {
    reply(429, 'limited', 'Gerade zu viele Anfragen. Bitte später erneut senden.');
}

// Nur neue Produkte: existiert der Barcode schon, wird nichts überschrieben.
[$code, $exists] = off_call($cfg, 'GET', '/api/v2/product/' . $data['barcode'] . '?fields=code');
if ($code === 0 || $exists === null) {
    reply(502, 'error', 'Open Food Facts ist gerade nicht erreichbar. Bitte später erneut senden.');
}
if (($exists['status'] ?? 0) === 1) {
    log_line($dataDir, 'exists ' . $data['barcode']);
    reply(200, 'exists', 'Diesen Barcode gibt es bei Open Food Facts bereits.');
}

[$code, $res] = off_call($cfg, 'POST', '/cgi/product_jqm2.pl', build_off_fields($data, (string) $cfg['off_user'], (string) $cfg['off_password'], (string) $cfg['salt']));
if ($code !== 200 || ($res['status'] ?? 0) !== 1) {
    log_line($dataDir, 'error ' . $data['barcode'] . ' http=' . $code . ' ' . substr((string) ($res['status_verbose'] ?? ''), 0, 80));
    reply(502, 'error', 'Open Food Facts hat den Eintrag nicht angenommen. Bitte später erneut senden.');
}
$photo = 'none';
if ($data['photo'] !== null) {
    // Das Foto ist freiwillig: scheitert es, bleibt das Produkt trotzdem angelegt.
    $tmp = tempnam(sys_get_temp_dir(), 'sp');
    file_put_contents($tmp, $data['photo']);
    $fields = build_off_image_fields($data, (string) $cfg['off_user'], (string) $cfg['off_password'], (string) $cfg['salt']);
    $fields['imgupload_nutrition'] = new CURLFile($tmp, 'image/jpeg', 'nutrition.jpg');
    [$icode, $ires] = off_call($cfg, 'POST', '/cgi/product_image_upload.pl', $fields, true);
    @unlink($tmp);
    $photo = ($icode === 200 && ($ires['status'] ?? '') === 'status ok') ? 'uploaded' : 'failed';
}
log_line($dataDir, 'created ' . $data['barcode'] . ' photo=' . $photo);
http_response_code(200);
echo json_encode(['status' => 'created', 'photo' => $photo, 'message' => 'Das Lebensmittel wurde bei Open Food Facts angelegt.'], JSON_UNESCAPED_UNICODE);
