package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.common.model.Asset;

public class UnsupportedPairException extends RuntimeException {

  private UnsupportedPairException(String message) {
    super(message);
  }

  public static UnsupportedPairException sameAssetOnBothSides(Asset asset) {
    return new UnsupportedPairException("A pair needs two different Assets, got %s and %s".formatted(asset, asset));
  }
}
