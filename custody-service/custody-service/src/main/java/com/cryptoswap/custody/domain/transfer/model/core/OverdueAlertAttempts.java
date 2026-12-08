package com.cryptoswap.custody.domain.transfer.model.core;

public record OverdueAlertAttempts(int max) {

  public OverdueAlertAttempts {
    if (max < 1) {
      throw new IllegalArgumentException("An overdue alert is tried at least once, not " + max + " times");
    }
  }
}
