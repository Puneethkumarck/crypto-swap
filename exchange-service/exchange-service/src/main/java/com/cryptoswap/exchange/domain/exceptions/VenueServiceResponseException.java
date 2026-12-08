package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

public class VenueServiceResponseException extends InternalException {

  private VenueServiceResponseException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceResponseException notAQuote(Throwable cause) {
    return new VenueServiceResponseException("venue-service answered without a usable quote", cause);
  }

  public static VenueServiceResponseException notAFundingAddress(Throwable cause) {
    return new VenueServiceResponseException("venue-service answered without a usable funding address", cause);
  }

  public static VenueServiceResponseException otherAsset(String asked, String answered) {
    return new VenueServiceResponseException(
      "venue-service gave the funding address of %s when asked for %s".formatted(answered, asked), null);
  }

  public static VenueServiceResponseException otherPair(String asked, String quoted) {
    return new VenueServiceResponseException("venue-service quoted %s when asked for %s".formatted(quoted, asked),
      null);
  }
}
