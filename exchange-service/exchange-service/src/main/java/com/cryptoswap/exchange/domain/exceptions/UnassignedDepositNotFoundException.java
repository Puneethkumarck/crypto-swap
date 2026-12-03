package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

// No unassigned deposit has this ID, or the key a result's reference names.
public class UnassignedDepositNotFoundException extends RuntimeException {

  private UnassignedDepositNotFoundException(String message) {
    super(message);
  }

  public static UnassignedDepositNotFoundException of(UUID publicId) {
    return new UnassignedDepositNotFoundException("No unassigned deposit has the ID %s".formatted(publicId));
  }

  public static UnassignedDepositNotFoundException ofReference(String reference) {
    return new UnassignedDepositNotFoundException("No unassigned deposit has the reference %s".formatted(reference));
  }
}
