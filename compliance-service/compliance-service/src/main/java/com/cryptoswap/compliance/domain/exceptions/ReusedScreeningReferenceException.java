package com.cryptoswap.compliance.domain.exceptions;

import java.util.UUID;

public final class ReusedScreeningReferenceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private ReusedScreeningReferenceException(String message) {
    super(message);
  }

  public static ReusedScreeningReferenceException forAnotherAddress(String reference, UUID recordedExchangeId,
    UUID requestedExchangeId) {
    return new ReusedScreeningReferenceException(("Reference %s is on record for another address of Exchange %s, "
      + "not this one of Exchange %s").formatted(reference, recordedExchangeId, requestedExchangeId));
  }

  public static ReusedScreeningReferenceException forAnotherDeposit(String reference, UUID recordedExchangeId,
    String recordedTransactionHash, UUID requestedExchangeId, String requestedTransactionHash) {
    return new ReusedScreeningReferenceException(("Reference %s is on record for Exchange %s and transaction %s, "
      + "not Exchange %s and transaction %s").formatted(reference, recordedExchangeId, recordedTransactionHash,
        requestedExchangeId, requestedTransactionHash));
  }
}
