package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;

// The custody vendor refused our request with a 4xx. What it refuses (wallet, coin, token) is
// our configuration, not the caller's request, so it is answered as a sanitised 500 (ADR-0019).
public class WalletClientException extends InternalException {

  private WalletClientException(String message, Throwable cause) {
    super(message, cause);
  }

  public static WalletClientException whileIssuingAddress(Asset asset, Throwable cause) {
    return new WalletClientException("The custody vendor refused to issue an address for %s".formatted(asset), cause);
  }

  public static WalletClientException whileFetchingTransfer(Asset asset, Throwable cause) {
    return new WalletClientException("The custody vendor refused to report a transfer for %s".formatted(asset), cause);
  }

  public static WalletClientException whileVerifyingAddress(Asset asset, Throwable cause) {
    return new WalletClientException("The custody vendor refused to verify an address for %s".formatted(asset),
      cause);
  }

  public static WalletClientException whileEstimatingFee(Asset asset, Throwable cause) {
    return new WalletClientException("The custody vendor refused to estimate the fee for %s".formatted(asset),
      cause);
  }

  public static WalletClientException whileListingWebhooks(String walletId, Throwable cause) {
    return new WalletClientException("The custody vendor refused to list the webhooks of wallet %s".formatted(walletId),
      cause);
  }

  public static WalletClientException whileAddingWebhook(String walletId, Throwable cause) {
    return new WalletClientException("The custody vendor refused to add a webhook to wallet %s".formatted(walletId),
      cause);
  }

  public static WalletClientException whileRemovingWebhook(String walletId, Throwable cause) {
    return new WalletClientException(
      "The custody vendor refused to remove a webhook from wallet %s".formatted(walletId),
      cause);
  }
}
