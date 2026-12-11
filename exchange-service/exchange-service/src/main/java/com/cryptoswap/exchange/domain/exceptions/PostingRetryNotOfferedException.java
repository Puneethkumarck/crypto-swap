package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;

public class PostingRetryNotOfferedException extends RuntimeException {

  private PostingRetryNotOfferedException(String message) {
    super(message);
  }

  public static PostingRetryNotOfferedException of(UnassignedDeposit deposit) {
    return new PostingRetryNotOfferedException("Unassigned deposit %s offers no Posting retry in status %s"
      .formatted(deposit.publicId(), deposit.getCurrentState()));
  }
}
