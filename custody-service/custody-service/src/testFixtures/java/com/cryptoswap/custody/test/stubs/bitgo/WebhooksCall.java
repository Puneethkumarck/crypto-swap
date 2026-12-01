package com.cryptoswap.custody.test.stubs.bitgo;

// The webhooks of one BitGo wallet.
public record WebhooksCall(String coin, String walletId) {
}
