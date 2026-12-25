<?php
declare(strict_types=1);

/**
 * Hilfsfunktionen des Vermittlers "Lebensmittel teilen". Spiegelt die Regeln aus
 * core/nutrition/FoodShare.kt und Nutrients.problemPer100: Änderungen immer an beiden Stellen.
 */

const MAX_KCAL_PER_100 = 900.0;
const MAX_MACROS_PER_100 = 102.0;
const MAX_PORTION_G = 5000.0;
const MAX_PHOTO_BYTES = 1_000_000;

/** Prüft EAN-8, UPC-A, EAN-13, GTIN-14 samt Prüfziffer. Liefert die Form wie in der App (8 oder 13 Stellen) oder null. */
function normalize_barcode(mixed $raw): ?string
{
    if (!is_string($raw) || !preg_match('/^[0-9]{8}$|^[0-9]{12,14}$/', $raw)) {
        return null;
    }
    $sum = 0;
    foreach (array_reverse(str_split(substr($raw, 0, -1))) as $i => $c) {
        $sum += (int) $c * ($i % 2 === 0 ? 3 : 1);
    }
    if ((10 - $sum % 10) % 10 !== (int) substr($raw, -1)) {
        return null;
    }
    $digits = ltrim($raw, '0');
    if ($digits === '') {
        return null;
    }
    return strlen($digits) <= 8 ? str_pad($digits, 8, '0', STR_PAD_LEFT) : str_pad($digits, 13, '0', STR_PAD_LEFT);
}

/**
 * Nummern, die GS1 nicht weltweit vergibt: 020-029 und 200-299 (Verteilung im Land), 040-049 und 0000000 (nur in einer Firma),
 * 050-059 (reserviert), 980-999 (Pfandbons, Gutscheine); bei EAN-8 alle mit 2 am Anfang. Erwartet die normalisierte Form.
 * Quelle: https://www.gs1.org/standards/id-keys/company-prefix
 */
function is_internal_barcode(string $code): bool
{
    if (str_starts_with($code, '0000000')) {
        return true;
    }
    if (strlen($code) === 8) {
        return $code[0] === '2';
    }
    $p = (int) substr($code, 0, 3);
    return ($p >= 20 && $p <= 29) || ($p >= 40 && $p <= 59) || ($p >= 200 && $p <= 299) || $p >= 980;
}

function clean_name(string $name): string
{
    $name = preg_replace('/[\p{Cc}\p{Cf}]+/u', ' ', $name) ?? '';
    $name = strip_tags($name);
    return trim(preg_replace('/\s+/u', ' ', $name) ?? '');
}

function is_number(mixed $v): bool
{
    return (is_int($v) || is_float($v)) && is_finite((float) $v);
}

/**
 * Prüft den Körper der Anfrage. Gibt [Fehlermeldung|null, bereinigte Daten|null] zurück.
 * @return array{0: ?string, 1: ?array<string, mixed>}
 */
function validate_request(mixed $in): array
{
    if (!is_array($in) || ($in['v'] ?? null) !== 1) {
        return ['Unbekannte Anfrage.', null];
    }
    if (($in['confirmedFromPackage'] ?? null) !== true) {
        return ['Die Herkunft der Werte wurde nicht bestätigt.', null];
    }
    $uuid = $in['appUuid'] ?? null;
    if (!is_string($uuid) || !preg_match('/^[0-9a-f]{32}$/', $uuid)) {
        return ['Ungültige Installations-ID.', null];
    }
    $version = $in['appVersion'] ?? '';
    if (!is_string($version) || !preg_match('/^[0-9]{1,3}(\.[0-9]{1,3}){1,3}$/', $version)) {
        return ['Ungültige App-Version.', null];
    }
    $lang = ($in['lang'] ?? 'de') === 'en' ? 'en' : 'de';
    $food = $in['food'] ?? null;
    if (!is_array($food)) {
        return ['Keine Lebensmitteldaten.', null];
    }
    $barcode = normalize_barcode($food['barcode'] ?? null);
    if ($barcode === null) {
        return ['Ungültiger Barcode.', null];
    }
    if (is_internal_barcode($barcode)) {
        return ['Interner Barcode, nicht weltweit eindeutig.', null];
    }
    $name = is_string($food['name'] ?? null) ? clean_name($food['name']) : '';
    $len = mb_strlen($name);
    if ($len < 2 || $len > 100) {
        return ['Der Name muss 2 bis 100 Zeichen lang sein.', null];
    }
    $brand = is_string($food['brands'] ?? null) ? clean_name($food['brands']) : '';
    if ($brand === '') {
        return ['Der Hersteller fehlt. Bitte aktualisiere die App.', null];
    }
    if (mb_strlen($brand) > 100) {
        return ['Der Hersteller ist zu lang.', null];
    }
    $n = [];
    foreach (['kcal', 'proteinG', 'carbsG', 'fatG'] as $k) {
        if (!is_number($food[$k] ?? null) || $food[$k] < 0) {
            return ['Ungültige Nährwerte.', null];
        }
        $n[$k] = round((float) $food[$k], 1);
    }
    if ($n['kcal'] <= 0 || $n['kcal'] > MAX_KCAL_PER_100) {
        return ['Die Kalorien sind nicht plausibel.', null];
    }
    if ($n['proteinG'] + $n['carbsG'] + $n['fatG'] > MAX_MACROS_PER_100) {
        return ['Eiweiß, Kohlenhydrate und Fett ergeben zusammen mehr als 100 g.', null];
    }
    $portion = $food['portionG'] ?? null;
    if ($portion !== null) {
        if (!is_number($portion) || $portion <= 0 || $portion > MAX_PORTION_G) {
            return ['Die Portionsgröße ist nicht plausibel.', null];
        }
        $portion = round((float) $portion, 1);
    }
    $photo = null;
    if (($in['photoJpegBase64'] ?? null) !== null) {
        if (($in['photoConfirmed'] ?? null) !== true) {
            return ['Die Erlaubnis zum Foto fehlt.', null];
        }
        $photo = is_string($in['photoJpegBase64']) ? base64_decode($in['photoJpegBase64'], true) : false;
        if ($photo === false || $photo === '' || strlen($photo) > MAX_PHOTO_BYTES || !str_starts_with($photo, "\xFF\xD8\xFF")) {
            return ['Das Foto ist ungültig oder zu groß.', null];
        }
        $info = @getimagesizefromstring($photo);
        if ($info === false || $info[2] !== IMAGETYPE_JPEG || $info[0] > 4000 || $info[1] > 4000 || $info[0] < 100 || $info[1] < 100) {
            return ['Das Foto ist ungültig oder zu groß.', null];
        }
    }
    return [null, [
        'photo' => $photo, 'uuid' => $uuid, 'version' => $version, 'lang' => $lang, 'barcode' => $barcode,
        'name' => $name, 'brand' => $brand, 'nutrients' => $n, 'portionG' => $portion,
    ]];
}

/**
 * Zählt einen Zugriff in einem festen Zeitfenster. Gibt false zurück, wenn das Limit erreicht ist.
 * Dateien liegen in $dir, der Schlüssel wird gehasht (kein Klartext von IP oder ID).
 */
function rate_hit(string $dir, string $key, int $windowSec, int $max, ?int $now = null): bool
{
    $now ??= time();
    if (!is_dir($dir) && !mkdir($dir, 0700, true) && !is_dir($dir)) {
        return false; // im Zweifel nicht senden
    }
    $file = $dir . '/' . hash('sha256', $key) . '.json';
    $fh = fopen($file, 'c+');
    if ($fh === false) {
        return false;
    }
    flock($fh, LOCK_EX);
    $raw = stream_get_contents($fh);
    $d = json_decode($raw ?: '', true);
    if (!is_array($d) || $now - (int) ($d['t'] ?? 0) >= $windowSec) {
        $d = ['t' => $now, 'n' => 0];
    }
    $ok = (int) $d['n'] < $max;
    if ($ok) {
        $d['n'] = (int) $d['n'] + 1;
    }
    ftruncate($fh, 0);
    rewind($fh);
    fwrite($fh, json_encode($d));
    flock($fh, LOCK_UN);
    fclose($fh);
    return $ok;
}

/** Löscht Zählerdateien, die älter als zwei Tage sind. */
function rate_cleanup(string $dir, int $now): void
{
    foreach (glob($dir . '/*.json') ?: [] as $f) {
        if ($now - (int) filemtime($f) > 2 * 86400) {
            @unlink($f);
        }
    }
}

/** Parameter für cgi/product_jqm2.pl von Open Food Facts. */
function build_off_fields(array $d, string $user, string $password, string $salt): array
{
    $f = [
        'code' => $d['barcode'],
        'user_id' => $user,
        'password' => $password,
        'app_name' => 'Stickpump',
        'app_version' => $d['version'],
        'app_uuid' => substr(hash_hmac('sha256', $d['uuid'], $salt), 0, 32),
        'comment' => 'Added with the Stickpump app',
        'lc' => $d['lang'],
        'cc' => 'de',
        'product_name' => $d['name'],
        'brands' => $d['brand'],
        'nutrition_data_per' => '100g',
        'nutriment_energy-kcal' => $d['nutrients']['kcal'],
        'nutriment_energy-kcal_unit' => 'kcal',
        'nutriment_proteins' => $d['nutrients']['proteinG'],
        'nutriment_proteins_unit' => 'g',
        'nutriment_carbohydrates' => $d['nutrients']['carbsG'],
        'nutriment_carbohydrates_unit' => 'g',
        'nutriment_fat' => $d['nutrients']['fatG'],
        'nutriment_fat_unit' => 'g',
    ];
    if ($d['portionG'] !== null) {
        $f['serving_size'] = rtrim(rtrim(number_format($d['portionG'], 1, '.', ''), '0'), '.') . ' g';
    }
    return $f;
}

/** Parameter für cgi/product_image_upload.pl (Foto der Nährwerttabelle). Die Datei selbst hängt der Aufrufer als CURLFile an. */
function build_off_image_fields(array $d, string $user, string $password, string $salt): array
{
    return [
        'code' => $d['barcode'],
        'user_id' => $user,
        'password' => $password,
        'imagefield' => 'nutrition',
        'app_name' => 'Stickpump',
        'app_version' => $d['version'],
        'app_uuid' => substr(hash_hmac('sha256', $d['uuid'], $salt), 0, 32),
    ];
}

const CONFIG_NAME = 'stickpump-private/share-food.config.php';

/** Mögliche Orte der Konfiguration, alle außerhalb des Webordners. Der erste lesbare gewinnt. */
function share_config_candidates(): array
{
    $c = [];
    if (($env = getenv('STICKPUMP_SHARE_CONFIG')) !== false && $env !== '') {
        $c[] = $env;
    }
    $docRoot = $_SERVER['DOCUMENT_ROOT'] ?? '';
    if ($docRoot !== '') {
        $c[] = dirname(rtrim($docRoot, '/')) . '/' . CONFIG_NAME;
        if (($real = realpath($docRoot)) !== false) {
            $c[] = dirname($real) . '/' . CONFIG_NAME;
        }
    }
    $c[] = dirname(__DIR__, 2) . '/' . CONFIG_NAME;
    if (($home = getenv('HOME')) !== false && $home !== '') {
        $c[] = rtrim($home, '/') . '/' . CONFIG_NAME;
    }
    if (function_exists('posix_getpwuid') && function_exists('posix_geteuid') && ($pw = @posix_getpwuid(posix_geteuid())) && !empty($pw['dir'])) {
        $c[] = rtrim($pw['dir'], '/') . '/' . CONFIG_NAME;
    }
    // Hetzner: Webordner unter /usr/www/users/<name>/, FTP-Home unter /usr/home/<name>/.
    foreach ([$docRoot !== '' ? (realpath($docRoot) ?: $docRoot) : '', realpath(__DIR__) ?: __DIR__] as $path) {
        if (preg_match('#^/usr/www/users/([^/]+)/#', $path . '/', $m)) {
            $c[] = '/usr/home/' . $m[1] . '/' . CONFIG_NAME;
        }
    }
    return array_values(array_unique($c));
}

/**
 * Wählt die erste lesbare Konfigurationsdatei, die nicht im Webordner liegt.
 * @return array{file: ?string, reason: ?string} reason: config_not_found | config_unreadable | config_in_webroot
 */
function find_config_file(array $candidates, ?string $docRoot = null): array
{
    $docRoot ??= $_SERVER['DOCUMENT_ROOT'] ?? '';
    $webRoots = array_filter([$docRoot !== '' ? realpath($docRoot) : false, realpath(__DIR__)]);
    $reason = 'config_not_found';
    foreach ($candidates as $f) {
        if (!is_file($f)) {
            continue;
        }
        if (!is_readable($f)) {
            $reason = 'config_unreadable';
            continue;
        }
        $real = realpath($f) ?: $f;
        foreach ($webRoots as $root) {
            if (str_starts_with($real, rtrim($root, '/') . '/')) {
                $reason = 'config_in_webroot';
                continue 2;
            }
        }
        return ['file' => $f, 'reason' => null];
    }
    return ['file' => null, 'reason' => $reason];
}

/**
 * Liest log.txt (Zeilen "<ISO-Zeit> created|exists|error <Barcode> ..."). Gibt die Einträge in Dateireihenfolge zurück,
 * nur Zeit, Ergebnis und Barcode, nie mehr. Unbekannte oder kaputte Zeilen werden übersprungen.
 * @return list<array{t: int, result: string, barcode: string}>
 */
function parse_share_log(string $text): array
{
    $out = [];
    foreach (explode("\n", $text) as $line) {
        if (preg_match('/^(\S+) (created|exists|error) ([0-9]{8,14})(?: |$)/', $line, $m) && ($t = strtotime($m[1])) !== false) {
            $out[] = ['t' => $t, 'result' => $m[2], 'barcode' => $m[3]];
        }
    }
    return $out;
}

/** Der Schlüssel zum Lesen des Protokolls: mindestens 32 Zeichen in der Konfiguration, Vergleich zeitkonstant. */
function log_key_valid(?string $configured, string $authorizationHeader): bool
{
    if ($configured === null || strlen($configured) < 32) {
        return false;
    }
    if (!preg_match('/^Bearer (\S+)$/', trim($authorizationHeader), $m)) {
        return false;
    }
    return hash_equals($configured, $m[1]);
}
