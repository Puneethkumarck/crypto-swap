package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.time.Duration;

// The Venue gave no complete, current answer, so there is no quote or funding address.
public class VenueUnavailableException extends RuntimeException {

  protected VenueUnavailableException(String message) {
    super(message);
  }

  protected VenueUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueUnavailableException marketNotTrading(String market) {
    return new VenueUnavailableException("The Venue's %s market is not trading".formatted(market));
  }

  public static VenueUnavailableException noPositivePrice(String market) {
    return new VenueUnavailableException("The Venue's %s market has no positive price".formatted(market));
  }

  public static VenueUnavailableException noAmountBetween(String market, CryptoAmount minimum, CryptoAmount maximum) {
    return new VenueUnavailableException("The Venue's %s limits leave no amount between %s and %s %s".formatted(
      market, minimum.value().toPlainString(), maximum.value().toPlainString(), minimum.asset()));
  }

  public static VenueUnavailableException unexpectedAnswer(String reason) {
    return new VenueUnavailableException(reason);
  }

  public static VenueUnavailableException unreadableAnswer(String venue, Throwable cause) {
    return new VenueUnavailableException("%s gave an answer that cannot be read".formatted(venue), cause);
  }

  public static VenueUnavailableException noAnswerWithin(Duration budget) {
    return new VenueUnavailableException("The Venue gave no answer within %d ms".formatted(budget.toMillis()));
  }

  // The Venue asks us to slow down; trying again at once would make it worse.
  public static VenueUnavailableException limitedRate(String venue, int status, Throwable cause) {
    return new VenueUnavailableException("%s limited our request rate with %d".formatted(venue, status), cause);
  }
}
