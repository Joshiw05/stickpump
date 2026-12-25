<?php
declare(strict_types=1);

/**
 * Lesende Abfrage des Protokolls für das Dashboard: GET /api/share-food-log.php?limit=200
 * Nur mit `Authorization: Bearer <log_read_key>` aus der Konfiguration. Ohne Schlüssel in der Konfiguration, bei falscher
 * Methode oder fehlender Konfiguration antwortet die Adresse mit 404, damit sie sich nicht erraten lässt.
 * Antwort: {"entries":[{"t":<unix>,"result":"created|exists|error","barcode":"..."}]}, neueste zuerst. Nie IP oder Installations-ID.
 */

require __DIR__ . '/share-food-lib.php';

function not_found(): never
{
    http_response_code(404);
    header('Content-Type: application/json; charset=utf-8');
    echo '{"status":"not_found"}';
    exit;
}

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store');

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'GET') {
    not_found();
}
$found = find_config_file(share_config_candidates());
if ($found['file'] === null) {
    not_found();
}
try {
    $cfg = require $found['file'];
} catch (Throwable $e) {
    $cfg = null;
}
$key = is_array($cfg) && is_string($cfg['log_read_key'] ?? null) ? $cfg['log_read_key'] : null;
if ($key === null || strlen($key) < 32) {
    not_found();
}
$dataDir = (string) ($cfg['data_dir'] ?? dirname($found['file']) . '/share-food-data');

// Manche Server (CGI/FastCGI) reichen den Header nicht als HTTP_AUTHORIZATION durch, dann hilft getallheaders().
$auth = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '';
if ($auth === '' && function_exists('getallheaders')) {
    foreach (getallheaders() as $name => $value) {
        if (strcasecmp((string) $name, 'Authorization') === 0) {
            $auth = (string) $value;
        }
    }
}
if (!log_key_valid($key, $auth)) {
    // Fehlversuche je IP begrenzen (die Prüfsumme der IP bleibt nur als Dateiname, wie beim Teilen).
    $ip = $_SERVER['REMOTE_ADDR'] ?? 'unknown';
    $rl = $dataDir . '/rl-logread';
    rate_cleanup($rl, time());
    if (!rate_hit($rl, 'logread:' . $ip . (string) ($cfg['salt'] ?? ''), 3600, 10)) {
        http_response_code(429);
        echo '{"status":"limited"}';
        exit;
    }
    http_response_code(401);
    header('WWW-Authenticate: Bearer');
    echo '{"status":"unauthorized"}';
    exit;
}

$limit = filter_var($_GET['limit'] ?? 200, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
$limit = $limit === false ? 200 : min($limit, 1000);

$entries = [];
foreach (['/log.txt.old', '/log.txt'] as $name) {
    $text = @file_get_contents($dataDir . $name);
    if ($text !== false) {
        array_push($entries, ...parse_share_log($text));
    }
}
$entries = array_slice(array_reverse($entries), 0, $limit);
echo json_encode(['entries' => $entries], JSON_UNESCAPED_UNICODE);
