package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

// venue-service answered with something that is not a usable quote: a body that cannot be read, a
// field missing, another pair, or terms the domain refuses.
public class VenueServiceResponseException extends InternalException {

  private VenueServiceResponseException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceResponseException notAQuote(Throwable cause) {
    return new VenueServiceResponseException("venue-service answered without a usable quote", cause);
  }

  public static VenueServiceResponseException otherPair(String asked, String quoted) {
    return new VenueServiceResponseException("venue-service quoted %s when asked for %s".formatted(quoted, asked),
      null);
  }
}
