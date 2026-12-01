package com.cryptoswap.custody.test.stubs.bitgo;

// The webhooks of one BitGo wallet. allTokens: the wallet holds a token Asset, so its webhooks
// are listed with ?allTokens=true.
public record WebhooksCall(String coin, String walletId, boolean allTokens) {
}
