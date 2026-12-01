package com.cryptoswap.custody.domain.exceptions;

import java.util.List;

// A reconciliation run in which one or more calls to the custody vendor failed, so a wallet may
// lack its transfer webhooks. Each call's exception is suppressed on it, so the log shows why each
// one failed.
public class TransferWebhookReconciliationException extends InternalException {

  private TransferWebhookReconciliationException(String message) {
    super(message);
  }

  // failures: each failed call's exception, whose message names the wallet.
  public static TransferWebhookReconciliationException callsFailed(List<? extends RuntimeException> failures) {
    var reasons = failures.stream().map(Throwable::getMessage).toList();
    var exception = new TransferWebhookReconciliationException(
      "%d call(s) to reconcile the transfer webhooks failed: %s".formatted(failures.size(), reasons));
    failures.forEach(exception::addSuppressed);
    return exception;
  }
}
