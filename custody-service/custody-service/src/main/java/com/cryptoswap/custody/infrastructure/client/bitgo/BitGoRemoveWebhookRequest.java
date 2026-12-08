package com.cryptoswap.custody.infrastructure.client.bitgo;

public record BitGoRemoveWebhookRequest(String type, String url, String id) {
}
