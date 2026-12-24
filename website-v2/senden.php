<?php
declare(strict_types=1);
require __DIR__ . '/_lib.php';
header('Content-Type: text/html; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: same-origin');

$lang = (($_POST['lang'] ?? 'de') === 'en') ? 'en' : 'de';
$t = T[$lang];
function fail(string $lang, array $keys, int $code = 400): never {
    http_response_code($code);
    $t = T[$lang];
    echo page_head($lang, $t['err_h']), '<h1>', h($t['err_h']), '</h1><ul>';
    foreach ($keys as $k) echo '<li>', h($t[$k]), '</li>';
    echo '</ul><p><a class="btn" href="kontakt.php">', h($t['back']), '</a></p>', page_foot($lang);
    exit;
}
if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') { header('Location: kontakt.php', true, 303); exit; }
if (!cfg_ok()) fail($lang, ['e_cfg'], 503);
// Herkunft prüfen, wenn der Browser sie mitschickt
$origin = $_SERVER['HTTP_ORIGIN'] ?? '';
if ($origin !== '' && strcasecmp((string) parse_url($origin, PHP_URL_HOST), explode(':', $_SERVER['HTTP_HOST'] ?? '')[0]) !== 0) fail($lang, ['e_tok'], 403);
// Honeypot: Menschen sehen das Feld nicht. Bots bekommen eine scheinbar erfolgreiche Antwort.
if (trim((string) ($_POST['website'] ?? '')) !== '') {
    echo page_head($lang, $t['ok_h']), '<h1>', h($t['ok_h']), '</h1><p>', h($t['ok_p']), '</p>', page_foot($lang); exit;
}
$tok = check_token((string) ($_POST['t'] ?? ''));
if ($tok === 2) fail($lang, ['e_fast']);
if ($tok === 3) fail($lang, ['e_old']);
if ($tok !== 0) fail($lang, ['e_tok']);

$rawName = (string) ($_POST['name'] ?? ''); $rawMail = (string) ($_POST['email'] ?? '');
$name = clean_line($rawName); $mail = trim($rawMail); $msg = clean_text((string) ($_POST['message'] ?? ''));
$errs = [];
if ($name === '' || mb_strlen($name) > 100) $errs[] = 'e_name';
// Zeilenumbrüche in E-Mail oder Name sind ein Zeichen für Header-Injection und werden abgelehnt
if (preg_match('/[\r\n\x00]/', $rawMail) || mb_strlen($mail) > 200 || !filter_var($mail, FILTER_VALIDATE_EMAIL)) $errs[] = 'e_mail';
$len = mb_strlen($msg);
if ($len < 10 || $len > 5000 || preg_match_all('~https?://|www\.~i', $msg) > 2) $errs[] = 'e_msg';
if (($_POST['consent'] ?? '') !== '1') $errs[] = 'e_consent';
if ($errs) fail($lang, $errs);
if (!rate_ok()) fail($lang, ['e_rate'], 429);

$c = cfg();
$subject = mb_encode_mimeheader('Kontaktformular stickpump.de', 'UTF-8', 'B', "\r\n");
$body = "Name: $name\nE-Mail: $mail\nSprache: $lang\n\n$msg\n";
$headers = [
    'From: Stickpump Kontaktformular <' . $c['from'] . '>',
    'Reply-To: ' . $mail,
    'MIME-Version: 1.0',
    'Content-Type: text/plain; charset=UTF-8',
    'Content-Transfer-Encoding: 8bit',
    'X-Mailer: stickpump-kontakt',
];
if (!empty($c['dry_run_file'])) {            // nur für Tests
    $sent = (bool) file_put_contents($c['dry_run_file'], "To: {$c['to']}\nSubject: $subject\n" . implode("\n", $headers) . "\n\n$body\n---\n", FILE_APPEND);
} else {
    $sent = mail($c['to'], $subject, $body, implode("\r\n", $headers), '-f' . $c['from']);
}
if (!$sent) fail($lang, ['e_send'], 502);
echo page_head($lang, $t['ok_h']), '<h1>', h($t['ok_h']), '</h1><p>', h($t['ok_p']), '</p>', page_foot($lang);
