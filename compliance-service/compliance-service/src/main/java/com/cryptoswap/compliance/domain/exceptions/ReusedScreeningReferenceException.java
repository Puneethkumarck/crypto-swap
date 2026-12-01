package com.cryptoswap.compliance.domain.exceptions;

import java.util.UUID;

// A request names a reference already on record for another deposit. Only a bug in the caller reuses a reference,
// and no redelivery fixes it, so the request goes to the dead-letter topic, which raises the alert.
public final class ReusedScreeningReferenceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private ReusedScreeningReferenceException(String message) {
    super(message);
  }

  public static ReusedScreeningReferenceException forAnotherDeposit(String reference, UUID recordedExchangeId,
    String recordedTransactionHash, UUID requestedExchangeId, String requestedTransactionHash) {
    return new ReusedScreeningReferenceException(("Reference %s is on record for Exchange %s and transaction %s, "
      + "not Exchange %s and transaction %s").formatted(reference, recordedExchangeId, recordedTransactionHash,
        requestedExchangeId, requestedTransactionHash));
  }
}
