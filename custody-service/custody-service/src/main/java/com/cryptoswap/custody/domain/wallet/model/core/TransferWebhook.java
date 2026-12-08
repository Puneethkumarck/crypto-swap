package com.cryptoswap.custody.domain.wallet.model.core;

public record TransferWebhook(String id, String url, int confirmations, Condition condition) {

  public enum Condition {
    USABLE, SUSPENDED, MISSING_TOKENS
  }

  public boolean usable() {
    return condition == Condition.USABLE;
  }
}
