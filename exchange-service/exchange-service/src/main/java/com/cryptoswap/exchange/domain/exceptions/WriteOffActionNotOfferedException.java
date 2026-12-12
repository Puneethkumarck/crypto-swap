package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffAction;

public class WriteOffActionNotOfferedException extends RuntimeException {

  private WriteOffActionNotOfferedException(String message) {
    super(message);
  }

  public static WriteOffActionNotOfferedException of(WriteOff writeOff, WriteOffAction action) {
    return new WriteOffActionNotOfferedException("Write-off %s offers no %s in status %s"
      .formatted(writeOff.publicId(), action, writeOff.getCurrentState()));
  }
}
