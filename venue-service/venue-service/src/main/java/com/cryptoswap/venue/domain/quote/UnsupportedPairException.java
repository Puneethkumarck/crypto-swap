package com.cryptoswap.venue.domain.quote;

public class UnsupportedPairException extends RuntimeException {

  public UnsupportedPairException(String message) {
    super(message);
  }
}
