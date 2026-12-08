package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;

public class SendNotTakenException extends RuntimeException implements RetryableException {

  private SendNotTakenException(String message, Throwable cause) {
    super(message, cause);
  }

  public static SendNotTakenException of(Asset asset, Throwable cause) {
    return new SendNotTakenException("The custody vendor did not take the send of %s".formatted(asset), cause);
  }
}
