package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class WriteOffNotFoundException extends RuntimeException {

  private WriteOffNotFoundException(String message) {
    super(message);
  }

  public static WriteOffNotFoundException of(UUID publicId) {
    return new WriteOffNotFoundException("No write-off has the ID %s".formatted(publicId));
  }

  public static WriteOffNotFoundException ofReference(String reference) {
    return new WriteOffNotFoundException("No write-off has the reference %s with that subject".formatted(reference));
  }
}
