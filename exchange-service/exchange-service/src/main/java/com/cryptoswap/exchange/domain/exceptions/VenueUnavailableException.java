package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import org.jspecify.annotations.Nullable;

public class VenueUnavailableException extends RuntimeException {

  private VenueUnavailableException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static VenueUnavailableException reported(Throwable cause) {
    return new VenueUnavailableException("venue-service reports the Venue unavailable", cause);
  }

  public static VenueUnavailableException noAmountBetween(CryptoAmount minimum, CryptoAmount maximum) {
    return new VenueUnavailableException(
      "No amount can be exchanged between the minimum %s and the maximum %s".formatted(minimum, maximum), null);
  }
}
