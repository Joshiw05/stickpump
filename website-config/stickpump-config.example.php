<?php
// Konfiguration für das Kontaktformular. NICHT in public_html legen, sondern eine Ebene darüber,
// als Datei "stickpump-config.php" (im Home-Verzeichnis des Hostings). Nie ins Repository.
return [
    'to'     => 'support@stickpump.de',   // Empfänger: dieses Postfach muss existieren
    'from'   => 'support@stickpump.de',    // Absender: eine Adresse der eigenen Domain
    'secret' => '',                       // mindestens 32 zufällige Zeichen, nur hier eintragen
    'dry_run_file' => null,               // nur für Tests, im Betrieb null lassen
];
