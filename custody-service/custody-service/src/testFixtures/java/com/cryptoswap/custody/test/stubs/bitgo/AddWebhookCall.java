package com.cryptoswap.custody.test.stubs.bitgo;

// A transfer webhook added to a wallet, calling custody-service's route.
public record AddWebhookCall(WebhooksCall wallet, int numConfirmations, boolean allToken) {
}
