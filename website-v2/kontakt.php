<?php
declare(strict_types=1);
require __DIR__ . '/_lib.php';
header('Content-Type: text/html; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
$tok = cfg_ok() ? make_token() : '';
?><!doctype html><html lang="de"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>Kontakt – Stickpump</title><link rel="stylesheet" href="style.css"><link rel="icon" href="assets/icon.png"></head><body><div class="wrap"><header><a class="brand" href="index.html"><svg class="mark" viewBox="0 0 100 100" aria-hidden="true"><circle cx="50" cy="26" r="11" fill="#F2F2F2"/><path d="M12 80L38 52M88 80L62 52M50 40V80" fill="none" stroke="#F2F2F2" stroke-width="9" stroke-linecap="round"/><circle cx="14" cy="82" r="11" fill="#FF6B5E"/><circle cx="86" cy="82" r="11" fill="#FF6B5E"/></svg><span>Stickpump</span></a><nav><a href="funktionen.html">Funktionen</a><a href="installation.html">Installation</a><a href="support.html">Support</a><a href="datenschutz.html">Datenschutz</a><a href="impressum.html">Impressum</a></nav></header>
<main>
<h1>Kontakt</h1>
<p>Schreib uns über das Formular oder direkt per E-Mail an <a href="mailto:kontakt@stickpump.de">kontakt@stickpump.de</a>.</p>
<?php if ($tok === ''): ?><p><span class="todo">Das Formular ist gerade nicht verfügbar. Bitte schreib uns direkt per E-Mail.</span></p><?php endif; ?>
<form class="cform" method="post" action="senden.php" accept-charset="utf-8" onsubmit="this.lang.value=document.documentElement.lang">
<input type="hidden" name="t" value="<?= h($tok) ?>"><input type="hidden" name="lang" value="de">
<div class="hp" aria-hidden="true"><label>Webseite<input type="text" name="website" tabindex="-1" autocomplete="off"></label></div>
<label><span>Name</span><input type="text" name="name" required maxlength="100" autocomplete="name"></label>
<label><span>E-Mail</span><input type="email" name="email" required maxlength="200" autocomplete="email"></label>
<label><span>Nachricht</span><textarea name="message" required minlength="10" maxlength="5000" rows="7"></textarea></label>
<label class="chk"><input type="checkbox" name="consent" value="1" required><span>Ich habe die <a href="datenschutz.html">Datenschutzerklärung</a> gelesen. Meine Angaben werden nur zur Beantwortung meiner Nachricht verwendet.</span></label>
<button class="btn" type="submit"<?= $tok === '' ? ' disabled' : '' ?>>Absenden</button>
</form>
</main>
<footer>© 2026 Stickpump · <a href="datenschutz.html">Datenschutz</a> · <a href="impressum.html">Impressum</a></footer></div><script src="i18n.js"></script></body></html>
