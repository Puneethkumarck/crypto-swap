package com.cryptoswap.venue.application.controller.quote;

public class UnknownAssetException extends RuntimeException {

  UnknownAssetException(String name) {
    super("Unknown Asset " + name);
  }
}
