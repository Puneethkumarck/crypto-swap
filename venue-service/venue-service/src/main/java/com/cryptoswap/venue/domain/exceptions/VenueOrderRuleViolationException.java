package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;

// A Venue Order was asked for a step only an order in flight may take (a claim, a placement
// attempt) after it settled. Trying again cannot change that, so it is not retryable.
public class VenueOrderRuleViolationException extends RuntimeException {

  private VenueOrderRuleViolationException(String message) {
    super(message);
  }

  public static VenueOrderRuleViolationException notInFlight(VenueOrder order) {
    return new VenueOrderRuleViolationException(
      "Venue Order %s is %s, not in flight".formatted(order.publicId(), order.getCurrentState()));
  }
}
