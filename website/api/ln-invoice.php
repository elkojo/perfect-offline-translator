<?php
declare(strict_types=1);

/**
 * Read-only BTC Lightning BOLT11 invoice generator for offlinetranslator.app.
 * Routes strictly to the project's AlbyHub Lightning Address (liberationtravel@getalby.com)
 * via LNURL-pay callback — zero private keys, zero admin credentials, strict input validation.
 */

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store, no-cache, must-revalidate');

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') !== 'GET') {
    http_response_code(405);
    echo json_encode(['status' => 'ERROR', 'reason' => 'Method not allowed']);
    exit;
}

$satsRaw = $_GET['sats'] ?? '5000';
if (!is_string($satsRaw) || !preg_match('/^\d{1,8}$/', $satsRaw)) {
    http_response_code(400);
    echo json_encode(['status' => 'ERROR', 'reason' => 'Invalid sats amount']);
    exit;
}

$sats = (int)$satsRaw;
if ($sats < 100 || $sats > 10000000) {
    http_response_code(400);
    echo json_encode(['status' => 'ERROR', 'reason' => 'Amount must be between 100 and 10,000,000 sats']);
    exit;
}

$commentRaw = $_GET['comment'] ?? 'Perfect Offline Translator donation';
if (!is_string($commentRaw)) {
    $commentRaw = 'Perfect Offline Translator donation';
}
$comment = trim(preg_replace('/[^\p{L}\p{N}\s.,!?@:+\-_()]/u', '', $commentRaw) ?? '');
if (mb_strlen($comment, 'UTF-8') > 120) {
    $comment = mb_substr($comment, 0, 120, 'UTF-8');
}
if ($comment === '') {
    $comment = 'Perfect Offline Translator donation';
}

$amountMsat = $sats * 1000;
$callbackUrl = 'https://getalby.com/lnurlp/liberationtravel/callback?'
    . http_build_query(['amount' => (string)$amountMsat, 'comment' => $comment]);

$ctx = stream_context_create([
    'http' => [
        'method' => 'GET',
        'timeout' => 10,
        'ignore_errors' => true,
        'header' => "User-Agent: PerfectOfflineTranslator-Web/1.1\r\nAccept: application/json\r\n",
    ],
    'ssl' => [
        'verify_peer' => true,
        'verify_peer_name' => true,
    ],
]);

$body = @file_get_contents($callbackUrl, false, $ctx);
if ($body === false) {
    http_response_code(502);
    echo json_encode(['status' => 'ERROR', 'reason' => 'Could not reach AlbyHub Lightning endpoint']);
    exit;
}

$decoded = json_decode($body, true);
$pr = is_array($decoded) ? ($decoded['pr'] ?? '') : '';
if (!is_string($pr) || !preg_match('/^lnbc[0-9a-z]{20,2500}$/i', $pr)) {
    http_response_code(502);
    echo json_encode(['status' => 'ERROR', 'reason' => 'Invalid Lightning invoice returned']);
    exit;
}

$qrDataUri = null;
if (is_executable('/usr/bin/qrencode')) {
    $descriptors = [
        0 => ['pipe', 'r'],
        1 => ['pipe', 'w'],
        2 => ['pipe', 'w'],
    ];
    $proc = @proc_open(
        ['/usr/bin/qrencode', '-t', 'SVG', '-m', '2', '--inline', '-o', '-'],
        $descriptors,
        $pipes
    );
    if (is_resource($proc)) {
        fwrite($pipes[0], 'LIGHTNING:' . strtoupper($pr));
        fclose($pipes[0]);
        $svg = stream_get_contents($pipes[1]);
        fclose($pipes[1]);
        fclose($pipes[2]);
        $exitCode = proc_close($proc);
        if ($exitCode === 0 && is_string($svg) && str_contains($svg, '<svg')) {
            $qrDataUri = 'data:image/svg+xml;base64,' . base64_encode($svg);
        }
    }
}

echo json_encode([
    'status' => 'OK',
    'sats' => $sats,
    'pr' => $pr,
    'qr_data_uri' => $qrDataUri,
    'lightning_address' => 'liberationtravel@getalby.com',
], JSON_UNESCAPED_SLASHES);
