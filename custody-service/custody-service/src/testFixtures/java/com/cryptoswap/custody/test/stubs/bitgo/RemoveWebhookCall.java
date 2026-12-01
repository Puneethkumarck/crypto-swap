package com.cryptoswap.custody.test.stubs.bitgo;

// A webhook removed from a wallet by BitGo's id for it.
public record RemoveWebhookCall(WebhooksCall wallet, String id, String url) {
}
