package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.Asset;

// A pair needs two different Assets.
public class UnsupportedPairException extends RuntimeException {

  private UnsupportedPairException(String message) {
    super(message);
  }

  public static UnsupportedPairException sameAssetOnBothSides(Asset asset) {
    return new UnsupportedPairException("A pair needs two different Assets, got %s and %s".formatted(asset, asset));
  }
}
