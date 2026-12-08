package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;

public class VenueOrderRuleViolationException extends RuntimeException {

  private VenueOrderRuleViolationException(String message) {
    super(message);
  }

  public static VenueOrderRuleViolationException notInFlight(VenueOrder order) {
    return new VenueOrderRuleViolationException(
      "Venue Order %s is %s, not in flight".formatted(order.publicId(), order.getCurrentState()));
  }
}
