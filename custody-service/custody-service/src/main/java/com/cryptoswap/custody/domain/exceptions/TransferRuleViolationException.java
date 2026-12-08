package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.transfer.model.core.Transfer;

public class TransferRuleViolationException extends InternalException {

  private TransferRuleViolationException(String message) {
    super(message);
  }

  public static TransferRuleViolationException notInFlight(Transfer transfer) {
    return new TransferRuleViolationException(
      "Transfer %s is %s, not in flight".formatted(transfer.publicId(), transfer.getCurrentState()));
  }

  public static TransferRuleViolationException notAccepted(Transfer transfer) {
    return new TransferRuleViolationException(
      "Transfer %s is %s, not an accepted send".formatted(transfer.publicId(), transfer.getCurrentState()));
  }
}
