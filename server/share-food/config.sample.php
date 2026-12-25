<?php
// Kopiere diese Datei nach  <Home>/stickpump-private/share-food.config.php  (AUSSERHALB von public_html!)
// und trage dort die echten Werte ein. Diese Vorlage enthält keine Geheimnisse.
return [
    'enabled' => true,
    // 'test' = Testserver world.openfoodfacts.net, 'live' = echte Datenbank. Erst nach erfolgreichem Test auf 'live' stellen.
    'environment' => 'test',
    'off_user' => 'DEIN-APP-KONTO',
    'off_password' => 'HIER-DAS-PASSWORT',
    // Zufälliger Text, mind. 32 Zeichen, z. B. mit:  php -r "echo bin2hex(random_bytes(24));"
    'salt' => 'ZUFALLSWERT',
    // Optional: Schlüssel für die Protokoll-Abfrage share-food-log.php (Dashboard), mind. 32 Zeichen, z. B. php -r "echo bin2hex(random_bytes(24));".
    // Ohne diesen Eintrag antwortet die Adresse mit 404.
    // 'log_read_key' => 'ZUFALLSWERT-MIND-32-ZEICHEN',
    'allowed_origins' => ['https://app.stickpump.de'],
    'limit_ip_per_hour' => 5,
    'limit_uuid_per_day' => 10,
    'limit_global_per_day' => 100,
];
