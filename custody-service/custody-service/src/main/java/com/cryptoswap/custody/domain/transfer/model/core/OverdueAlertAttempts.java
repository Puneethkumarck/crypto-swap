package com.cryptoswap.custody.domain.transfer.model.core;

// How many times the overdue job tries to record its alert on one transfer before it gives that
// alert up (application.schedule.transfer-confirmation-overdue.max-attempts, the Architecture
// Standards' scheduled-job rule). The transfer stays in flight either way.
public record OverdueAlertAttempts(int max) {

  public OverdueAlertAttempts {
    if (max < 1) {
      throw new IllegalArgumentException("An overdue alert is tried at least once, not " + max + " times");
    }
  }
}
