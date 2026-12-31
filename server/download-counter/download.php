<?php
// Download-Zähler für stickpump.de: /download.php leitet zur neuesten APK weiter und zählt jede Internetadresse einmal,
// /download.php?count nennt die Zahl. Gespeichert wird nur eine Prüfsumme der Adresse, nie die Adresse selbst.
// shortcut: eine Datei mit allen Prüfsummen, bei Zehntausenden Downloads auf SQLite wechseln.

const APK = 'https://github.com/Joshiw05/stickpump/releases/latest/download/Stickpump.apk';

/** Datenordner neben public_html, nie darin. null, solange es `stickpump-private` nicht gibt. */
function data_dir(): ?string
{
    $root = rtrim($_SERVER['DOCUMENT_ROOT'] ?? '', '/');
    $bases = [dirname($root), dirname(realpath($root) ?: $root), (string) getenv('HOME')];
    // Hetzner: Webordner unter /usr/www/users/<name>/, FTP-Home unter /usr/home/<name>/.
    if (preg_match('#^/usr/www/users/([^/]+)#', realpath(__DIR__) ?: __DIR__, $m)) {
        $bases[] = '/usr/home/' . $m[1];
    }
    foreach ($bases as $base) {
        $private = $base . '/stickpump-private';
        if ($base !== '' && is_dir($private)) {
            $dir = $private . '/download-counter';
            return is_dir($dir) || @mkdir($dir, 0700) ? $dir : null;
        }
    }
    return null;
}

/** Bei IPv6 nur die erste Hälfte: Die zweite wechselt bei vielen Geräten täglich. */
function address_key(string $ip): string
{
    $packed = @inet_pton($ip);
    return $packed !== false && strlen($packed) === 16 ? substr($packed, 0, 8) : $ip;
}

function count_once(string $dir, string $ip): void
{
    $file = @fopen($dir . '/downloads.txt', 'c+');
    if ($file === false || !flock($file, LOCK_EX)) {
        return;
    }
    $lines = array_filter(explode("\n", (string) stream_get_contents($file)));
    // Die erste Zeile ist der geheime Schlüssel, ohne ihn lässt sich keine Adresse nachrechnen.
    if (!$lines) {
        $lines = [bin2hex(random_bytes(24))];
        fwrite($file, $lines[0] . "\n");
    }
    $hash = hash_hmac('sha256', address_key($ip), $lines[0]);
    if (!in_array($hash, $lines, true)) {
        fwrite($file, $hash . "\n");
    }
    fclose($file);
}

function total(string $dir): int
{
    $lines = @file($dir . '/downloads.txt', FILE_SKIP_EMPTY_LINES);
    return $lines ? count($lines) - 1 : 0;
}

$dir = data_dir();
header('Cache-Control: no-store');
if (isset($_GET['count'])) {
    header('Content-Type: application/json');
    echo json_encode($dir === null ? ['total' => 0, 'error' => 'no_storage'] : ['total' => total($dir)]);
    return;
}
// Suchmaschinen und Link-Vorschauen zählen nicht. Weitergeleitet wird immer, auch wenn das Zählen scheitert.
$agent = $_SERVER['HTTP_USER_AGENT'] ?? '';
if ($dir !== null && ($_SERVER['REQUEST_METHOD'] ?? '') === 'GET' && $agent !== '' && !preg_match('/bot|crawl|spider|preview|curl|wget/i', $agent)) {
    count_once($dir, $_SERVER['REMOTE_ADDR'] ?? '');
}
header('Location: ' . APK, true, 302);
