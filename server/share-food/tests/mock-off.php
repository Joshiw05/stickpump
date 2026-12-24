<?php
// Attrappe von Open Food Facts für tests/run.sh. Barcode 4006381333931 "existiert", alle anderen sind neu.
$path = parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH);
header('Content-Type: application/json');
if (str_starts_with($path, '/api/v2/product/')) {
    $code = basename($path);
    echo json_encode($code === '4006381333931' ? ['status' => 1, 'code' => $code] : ['status' => 0, 'status_verbose' => 'product not found']);
} elseif ($path === '/cgi/product_jqm2.pl') {
    file_put_contents(getenv('MOCK_LOG'), json_encode($_POST) . "\n", FILE_APPEND);
    echo json_encode(($_POST['code'] ?? '') === '4000000000013' ? ['status' => 0, 'status_verbose' => 'nope'] : ['status' => 1, 'status_verbose' => 'fields saved']);
} elseif ($path === '/cgi/product_image_upload.pl') {
    file_put_contents(getenv('MOCK_LOG'), 'IMAGE ' . json_encode(array_keys($_FILES)) . ' ' . ($_POST['imagefield'] ?? '') . "\n", FILE_APPEND);
    echo json_encode(['status' => 'status ok', 'imgid' => 1]);
} else {
    http_response_code(404);
}
