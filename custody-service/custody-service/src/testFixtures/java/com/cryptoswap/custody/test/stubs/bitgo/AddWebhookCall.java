package com.cryptoswap.custody.test.stubs.bitgo;

public record AddWebhookCall(WebhooksCall wallet, int numConfirmations, boolean allToken) {
}
