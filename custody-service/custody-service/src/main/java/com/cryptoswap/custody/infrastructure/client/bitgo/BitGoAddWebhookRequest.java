package com.cryptoswap.custody.infrastructure.client.bitgo;

public record BitGoAddWebhookRequest(String type, String url, int numConfirmations, boolean allToken, String label,
  boolean listenToFailureStates) {
}
