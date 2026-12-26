<?php
declare(strict_types=1);
// Gemeinsame Funktionen für das Kontaktformular. Wird nie direkt aufgerufen (siehe .htaccess).

function cfg_paths(): array {
    // Feste, wenige Orte, alle außerhalb des Webordners. Nichts davon wird ausgegeben.
    $f = '/stickpump-config.php';
    $p = [];
    if (($e = getenv('STICKPUMP_CONFIG')) !== false && $e !== '') $p[] = $e;
    $p[] = dirname(__DIR__) . $f;
    $dr = (string)($_SERVER['DOCUMENT_ROOT'] ?? '');
    if ($dr !== '') $p[] = dirname(rtrim($dr, '/')) . $f;
    if (($h = getenv('HOME')) !== false && $h !== '') $p[] = rtrim($h, '/') . $f;
    // Hetzner: Webordner unter /usr/www/users/NAME, Home unter /usr/home/NAME (Name zur Laufzeit abgeleitet)
    if (preg_match('#^/usr/www/users/([^/]+)/#', __DIR__ . '/', $m)) $p[] = '/usr/home/' . $m[1] . $f;
    return array_values(array_unique($p));
}
function cfg(): array {
    static $c = null;
    if ($c !== null) return $c;
    $c = [];
    foreach (cfg_paths() as $path) {
        if (@is_file($path) && @is_readable($path)) {
            $r = @include $path;
            if (is_array($r)) { $c = $r; break; }
        }
    }
    return $c;
}
function cfg_ok(): bool {
    $c = cfg();
    return isset($c['to'], $c['from'], $c['secret'])
        && filter_var($c['to'], FILTER_VALIDATE_EMAIL) && filter_var($c['from'], FILTER_VALIDATE_EMAIL)
        && is_string($c['secret']) && strlen($c['secret']) >= 32;
}
function make_token(): string {
    $ts = (string) time();
    return $ts . '.' . hash_hmac('sha256', $ts, cfg()['secret']);
}
/** 0 = ok, 1 = ungültig, 2 = zu schnell, 3 = abgelaufen */
function check_token(string $t): int {
    if (!preg_match('/^(\d{9,12})\.([0-9a-f]{64})$/', $t, $m)) return 1;
    if (!hash_equals(hash_hmac('sha256', $m[1], cfg()['secret']), $m[2])) return 1;
    $age = time() - (int) $m[1];
    if ($age < 4) return 2;
    if ($age > 7200) return 3;
    return 0;
}
/** Höchstens 5 Nachrichten pro Stunde und IP, 80 pro Tag insgesamt. Gespeichert wird nur ein Hash. */
function rate_ok(): bool {
    $dir = sys_get_temp_dir() . '/stickpump-rl';
    if (!is_dir($dir) && !@mkdir($dir, 0700, true) && !is_dir($dir)) return true;
    $ip = hash_hmac('sha256', $_SERVER['REMOTE_ADDR'] ?? 'x', cfg()['secret']);
    $ok = true;
    foreach ([[$dir . '/ip-' . substr($ip, 0, 32), 3600, 5], [$dir . '/all', 86400, 80]] as [$f, $win, $max]) {
        $h = @fopen($f, 'c+');
        if (!$h) continue;
        flock($h, LOCK_EX);
        $ts = array_filter(array_map('intval', explode("\n", (string) stream_get_contents($h))), fn($x) => $x > time() - $win);
        if (count($ts) >= $max) { $ok = false; } else { $ts[] = time(); }
        ftruncate($h, 0); rewind($h); fwrite($h, implode("\n", $ts)); fflush($h);
        flock($h, LOCK_UN); fclose($h);
        if (!$ok) break;
    }
    return $ok;
}
function clean_line(string $s): string {
    $s = preg_replace('/[\x00-\x1F\x7F]+/u', ' ', $s) ?? '';
    return trim(preg_replace('/\s+/u', ' ', $s) ?? '');
}
function clean_text(string $s): string {
    $s = str_replace(["\r\n", "\r"], "\n", $s);
    $s = preg_replace('/[\x00-\x08\x0B\x0C\x0E-\x1F\x7F]/u', '', $s) ?? '';
    return trim($s);
}
function h(string $s): string { return htmlspecialchars($s, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8'); }

const T = [
 'de' => [
  'features' => 'Funktionen', 'install' => 'Installation', 'support' => 'Support', 'privacy' => 'Datenschutz', 'legal' => 'Impressum',
  'ok_h' => 'Danke, deine Nachricht ist angekommen.', 'ok_p' => 'Wir antworten an die angegebene E-Mail-Adresse.',
  'err_h' => 'Das hat nicht geklappt.', 'back' => 'Zurück zum Formular',
  'e_name' => 'Bitte gib deinen Namen an (höchstens 100 Zeichen).', 'e_mail' => 'Bitte gib eine gültige E-Mail-Adresse an.',
  'e_msg' => 'Die Nachricht muss zwischen 10 und 5000 Zeichen lang sein und darf höchstens zwei Links enthalten.',
  'e_consent' => 'Bitte bestätige den Hinweis zum Datenschutz.', 'e_fast' => 'Das ging zu schnell. Bitte versuche es in einigen Sekunden noch einmal.',
  'e_old' => 'Das Formular ist abgelaufen. Bitte lade die Seite neu.', 'e_tok' => 'Das Formular ist ungültig. Bitte lade die Seite neu.',
  'e_rate' => 'Zu viele Nachrichten. Bitte versuche es später noch einmal oder schreibe direkt an die E-Mail-Adresse im Impressum.',
  'e_send' => 'Die Nachricht konnte nicht gesendet werden. Bitte schreibe direkt an die E-Mail-Adresse im Impressum.',
  'e_cfg' => 'Das Kontaktformular ist gerade nicht verfügbar. Bitte schreibe direkt an die E-Mail-Adresse im Impressum.',
  'foot' => '© 2026 Stickpump',
 ],
 'en' => [
  'features' => 'Features', 'install' => 'Installation', 'support' => 'Support', 'privacy' => 'Privacy', 'legal' => 'Legal notice',
  'ok_h' => 'Thanks, your message has arrived.', 'ok_p' => 'We will reply to the email address you gave.',
  'err_h' => 'That did not work.', 'back' => 'Back to the form',
  'e_name' => 'Please enter your name (at most 100 characters).', 'e_mail' => 'Please enter a valid email address.',
  'e_msg' => 'The message must be between 10 and 5000 characters long and may contain at most two links.',
  'e_consent' => 'Please confirm the privacy notice.', 'e_fast' => 'That was too fast. Please try again in a few seconds.',
  'e_old' => 'The form has expired. Please reload the page.', 'e_tok' => 'The form is invalid. Please reload the page.',
  'e_rate' => 'Too many messages. Please try again later or write directly to the email address in the legal notice.',
  'e_send' => 'The message could not be sent. Please write directly to the email address in the legal notice.',
  'e_cfg' => 'The contact form is not available right now. Please write directly to the email address in the legal notice.',
  'foot' => '© 2026 Stickpump',
 ],
];
function page_head(string $lang, string $title): string {
    $t = T[$lang];
    return '<!doctype html><html lang="' . $lang . '"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>' . h($title) . '</title><link rel="stylesheet" href="style.css"><link rel="icon" href="assets/icon.png"></head><body><div class="wrap"><header><a class="brand" href="index.html"><svg class="mark" viewBox="0 0 100 100" aria-hidden="true"><circle cx="50" cy="26" r="11" fill="#F2F2F2"/><path d="M12 80L38 52M88 80L62 52M50 40V80" fill="none" stroke="#F2F2F2" stroke-width="9" stroke-linecap="round"/><circle cx="14" cy="82" r="11" fill="#FF6B5E"/><circle cx="86" cy="82" r="11" fill="#FF6B5E"/></svg><span>Stickpump</span></a><button class="menubtn" type="button" aria-expanded="false" aria-controls="sitenav">Menü</button><nav id="sitenav"><a class="navdemo" href="index.html#demo">Demo</a><a href="funktionen.html">' . $t['features'] . '</a><a href="installation.html">' . $t['install'] . '</a><a href="support.html">' . $t['support'] . '</a><a href="datenschutz.html">' . $t['privacy'] . '</a><a href="impressum.html">' . $t['legal'] . '</a></nav></header><main>';
}
function page_foot(string $lang): string {
    $t = T[$lang];
    return '</main><footer>' . $t['foot'] . ' · <a href="datenschutz.html">' . $t['privacy'] . '</a> · <a href="impressum.html">' . $t['legal'] . '</a></footer></div></body></html>';
}
