package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;

// The custody vendor answered 5xx, timed out or could not be reached.
public class WalletServerException extends InternalException implements RetryableException {

  private WalletServerException(String message, Throwable cause) {
    super(message, cause);
  }

  public static WalletServerException whileIssuingAddress(Asset asset, Throwable cause) {
    return new WalletServerException("The custody vendor could not issue an address for %s".formatted(asset), cause);
  }

  public static WalletServerException whileVerifyingAddress(Asset asset, Throwable cause) {
    return new WalletServerException("The custody vendor could not verify an address for %s".formatted(asset),
      cause);
  }
}
