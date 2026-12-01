package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;

// The custody vendor did not take the send: it could not be connected to, or it limited us (429,
// 418) before reading the request. Nothing was sent by this attempt, so the transfer's first
// attempt may be forgotten and the request is tried again.
public class SendNotTakenException extends RuntimeException implements RetryableException {

  private SendNotTakenException(String message, Throwable cause) {
    super(message, cause);
  }

  public static SendNotTakenException of(Asset asset, Throwable cause) {
    return new SendNotTakenException("The custody vendor did not take the send of %s".formatted(asset), cause);
  }
}
