package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.Asset;

// The amount a Guest entered has more decimal places than its Asset can carry.
public class TooManyDecimalsException extends RuntimeException {

  private TooManyDecimalsException(String message) {
    super(message);
  }

  public static TooManyDecimalsException forAsset(Asset asset) {
    return new TooManyDecimalsException(
      "%s allows at most %d decimal places".formatted(asset, asset.decimals()));
  }
}
