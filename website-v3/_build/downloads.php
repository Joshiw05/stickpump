<?php
// Download-Zähler der Android-App. Fragt die öffentlichen Release-Zahlen von GitHub serverseitig ab
// und merkt sie sich eine Stunde. Besucher sprechen nur mit dieser Webseite, nichts über sie wird gespeichert.
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: public, max-age=600');
header('X-Content-Type-Options: nosniff');

const REPO = 'Joshiw05/stickpump';
const TTL = 3600;

// Gezählt wird ab Version 5.0.0. Feste Untergrenze je Release (Stand 26.12.2026): Wird eine Release-Datei gelöscht, bleibt ihre Zahl erhalten.
$base = [
  'v5.4.1'=>7,
  'v5.4.0'=>5,
  'v5.3.0'=>5,
  'v5.2.0'=>5,
  'v5.1.3'=>4,
  'v5.1.2'=>4,
  'v5.1.1'=>3,
  'v5.1.0'=>4,
  'v5.0.0'=>4,
];

function fetch_releases(): ?array {
    $all = [];
    for ($page = 1; $page <= 3; $page++) {
        $url = 'https://api.github.com/repos/' . REPO . '/releases?per_page=100&page=' . $page;
        $body = null;
        if (function_exists('curl_init')) {
            $ch = curl_init($url);
            curl_setopt_array($ch, [CURLOPT_RETURNTRANSFER => true, CURLOPT_TIMEOUT => 6, CURLOPT_CONNECTTIMEOUT => 4,
                CURLOPT_HTTPHEADER => ['User-Agent: stickpump-website', 'Accept: application/vnd.github+json']]);
            $body = curl_exec($ch);
            $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
            curl_close($ch);
            if ($code !== 200) $body = null;
        } else {
            $ctx = stream_context_create(['http' => ['timeout' => 6, 'header' => "User-Agent: stickpump-website\r\nAccept: application/vnd.github+json\r\n"]]);
            $body = @file_get_contents($url, false, $ctx);
        }
        $data = is_string($body) ? json_decode($body, true) : null;
        if (!is_array($data) || ($data && !isset($data[0]['tag_name']))) return $page === 1 ? null : $all;
        $all = array_merge($all, $data);
        if (count($data) < 100) break;
    }
    return $all;
}

function apk_count_by_tag(array $releases): array {
    $out = [];
    foreach ($releases as $r) {
        $n = 0;
        foreach ($r['assets'] ?? [] as $a) {
            if (preg_match('/^Stickpump(-\d+\.\d+\.\d+)?\.apk$/', (string)($a['name'] ?? ''))) $n += (int)($a['download_count'] ?? 0);
        }
        $out[(string)$r['tag_name']] = $n;
    }
    return $out;
}

$cacheFile = sys_get_temp_dir() . '/stickpump-downloads.json';
$live = null;
$fresh = false;
if (is_file($cacheFile)) {
    $c = json_decode((string)@file_get_contents($cacheFile), true);
    if (is_array($c) && isset($c['live']) && is_array($c['live'])) {
        $live = $c['live'];
        $fresh = (time() - (int)($c['at'] ?? 0)) < TTL;
    }
}
if (!$fresh) {
    $rel = fetch_releases();
    if ($rel !== null) {
        $live = apk_count_by_tag($rel);
        @file_put_contents($cacheFile, json_encode(['at' => time(), 'live' => $live]), LOCK_EX);
    } elseif (is_file($cacheFile)) {
        @touch($cacheFile); // nicht bei jedem Besuch erneut GitHub fragen
    }
}

$total = 0;
foreach (array_unique(array_merge(array_keys($base), array_keys($live ?? []))) as $tag) {
    if (version_compare(ltrim((string)$tag, 'v'), '5.0.0', '<')) continue;
    $total += max($base[$tag] ?? 0, $live[$tag] ?? 0);
}
echo json_encode(['total' => $total, 'live' => $live !== null]);
