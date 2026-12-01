package com.cryptoswap.custody.infrastructure.client.bitgo;

// Removes one wallet webhook (DELETE /api/v2/{coin}/wallet/{walletId}/webhooks): the id names
// it, and the type and URL are the ones BitGo lists for it.
public record BitGoRemoveWebhookRequest(String type, String url, String id) {
}
