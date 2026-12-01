package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.transfer.model.core.Transfer;

// A transfer was asked for a step only a transfer in flight may take (a claim, a hold, a send
// attempt) after it settled. Trying again cannot change that, so it is not retryable.
public class TransferRuleViolationException extends InternalException {

  private TransferRuleViolationException(String message) {
    super(message);
  }

  public static TransferRuleViolationException notInFlight(Transfer transfer) {
    return new TransferRuleViolationException(
      "Transfer %s is %s, not in flight".formatted(transfer.publicId(), transfer.getCurrentState()));
  }
}
