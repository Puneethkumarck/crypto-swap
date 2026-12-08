package com.cryptoswap.custody.domain.exceptions;

import java.util.List;

public class TransferWebhookReconciliationException extends InternalException {

  private TransferWebhookReconciliationException(String message) {
    super(message);
  }

  public static TransferWebhookReconciliationException callsFailed(List<? extends RuntimeException> failures) {
    var reasons = failures.stream().map(Throwable::getMessage).toList();
    var exception = new TransferWebhookReconciliationException(
      "%d call(s) to reconcile the transfer webhooks failed: %s".formatted(failures.size(), reasons));
    failures.forEach(exception::addSuppressed);
    return exception;
  }
}
