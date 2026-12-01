package com.cryptoswap.custody.domain.exceptions;

import java.util.List;

// A reconciliation run left one or more custody vendor wallets without their transfer webhooks.
// Each wallet's failure is suppressed on it, so the log shows why each one failed.
public class TransferWebhookReconciliationException extends InternalException {

  private TransferWebhookReconciliationException(String message) {
    super(message);
  }

  // failures: each failed wallet's exception, whose message names the wallet.
  public static TransferWebhookReconciliationException walletsFailed(List<? extends RuntimeException> failures) {
    var reasons = failures.stream().map(Throwable::getMessage).toList();
    var exception = new TransferWebhookReconciliationException(
      "The transfer webhooks of %d wallet(s) could not be reconciled: %s".formatted(failures.size(), reasons));
    failures.forEach(exception::addSuppressed);
    return exception;
  }
}
