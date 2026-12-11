package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class ExtraDepositNotFoundException extends RuntimeException {

  private ExtraDepositNotFoundException(String message) {
    super(message);
  }

  public static ExtraDepositNotFoundException of(UUID exchangeId, UUID depositId) {
    return new ExtraDepositNotFoundException("Exchange %s has no extra deposit %s".formatted(exchangeId, depositId));
  }

  public static ExtraDepositNotFoundException ofTransfer(UUID exchangeId, String transferId) {
    return new ExtraDepositNotFoundException("Exchange %s has no cooldown deposit of transfer %s"
      .formatted(exchangeId, transferId));
  }
}
