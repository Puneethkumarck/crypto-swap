package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.UUID;

public class DepositBelowNetworkFeeException extends RuntimeException {

  private DepositBelowNetworkFeeException(String message) {
    super(message);
  }

  public static DepositBelowNetworkFeeException of(UUID publicId, CryptoAmount amount, CryptoAmount fee) {
    return new DepositBelowNetworkFeeException(
      "Unassigned deposit %s of %s is no larger than the network fee of %s".formatted(publicId, amount, fee));
  }

  public static DepositBelowNetworkFeeException ofExtraDeposit(UUID publicId, CryptoAmount amount,
    CryptoAmount fee) {
    return new DepositBelowNetworkFeeException(
      "Extra deposit %s of %s is no larger than the network fee of %s".formatted(publicId, amount, fee));
  }
}
