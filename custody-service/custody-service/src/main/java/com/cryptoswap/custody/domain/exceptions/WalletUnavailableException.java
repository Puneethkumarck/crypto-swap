package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;

public class WalletUnavailableException extends InternalException {

  private WalletUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }

  public static WalletUnavailableException whileIssuingAddress(Asset asset, Throwable cause) {
    return new WalletUnavailableException("The custody vendor could not issue an address for %s".formatted(asset),
      cause);
  }

  public static WalletUnavailableException whileVerifyingAddress(Asset asset, Throwable cause) {
    return new WalletUnavailableException("The custody vendor could not verify an address for %s".formatted(asset),
      cause);
  }
}
