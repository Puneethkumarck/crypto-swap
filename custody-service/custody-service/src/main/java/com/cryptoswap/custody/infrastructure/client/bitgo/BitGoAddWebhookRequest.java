package com.cryptoswap.custody.infrastructure.client.bitgo;

// A wallet webhook (POST /api/v2/{coin}/wallet/{walletId}/webhooks). BitGo signs every webhook
// with the account's one webhook secret, so none is sent here.
public record BitGoAddWebhookRequest(String type, String url, int numConfirmations, boolean allToken, String label) {
}
