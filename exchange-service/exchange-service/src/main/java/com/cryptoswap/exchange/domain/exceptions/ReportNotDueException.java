package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;

public class ReportNotDueException extends RuntimeException {

  private ReportNotDueException(String message) {
    super(message);
  }

  public static ReportNotDueException of(ExtraDeposit deposit) {
    return new ReportNotDueException("Cooldown deposit %s has no report due in status %s"
      .formatted(deposit.publicId(), deposit.getCurrentState()));
  }
}
