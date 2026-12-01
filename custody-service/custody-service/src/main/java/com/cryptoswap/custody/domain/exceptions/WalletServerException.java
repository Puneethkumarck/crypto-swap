package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;

// The custody vendor answered 5xx, timed out or could not be reached. Answered 503 with our own
// code (ADR-0019), so it is not an InternalException, which always maps to 500.
public class WalletServerException extends RuntimeException implements RetryableException {

  private WalletServerException(String message, Throwable cause) {
    super(message, cause);
  }

  public static WalletServerException whileIssuingAddress(Asset asset, Throwable cause) {
    return new WalletServerException("The custody vendor could not issue an address for %s".formatted(asset), cause);
  }

  public static WalletServerException whileFetchingTransfer(Asset asset, Throwable cause) {
    return new WalletServerException("The custody vendor could not report a transfer for %s".formatted(asset), cause);
  }

  public static WalletServerException whileVerifyingAddress(Asset asset, Throwable cause) {
    return new WalletServerException("The custody vendor could not verify an address for %s".formatted(asset),
      cause);
  }

  public static WalletServerException whileSending(Asset asset, Throwable cause) {
    return new WalletServerException("The custody vendor could not send %s".formatted(asset), cause);
  }

  public static WalletServerException whileEstimatingFee(Asset asset, Throwable cause) {
    return new WalletServerException("The custody vendor could not estimate the fee for %s".formatted(asset), cause);
  }

  public static WalletServerException whileListingWebhooks(String walletId, Throwable cause) {
    return new WalletServerException("The custody vendor could not list the webhooks of wallet %s".formatted(walletId),
      cause);
  }

  public static WalletServerException whileAddingWebhook(String walletId, Throwable cause) {
    return new WalletServerException("The custody vendor could not add a webhook to wallet %s".formatted(walletId),
      cause);
  }

  public static WalletServerException whileRemovingWebhook(String walletId, Throwable cause) {
    return new WalletServerException("The custody vendor could not remove a webhook from wallet %s".formatted(walletId),
      cause);
  }
}
