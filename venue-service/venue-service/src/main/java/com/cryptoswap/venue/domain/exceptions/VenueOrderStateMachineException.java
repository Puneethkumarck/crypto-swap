package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;

public class VenueOrderStateMachineException extends RuntimeException implements RetryableException {

  public VenueOrderStateMachineException(VenueOrder subject, VenueOrder.Status target) {
    super("Venue Order %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(),
      target));
  }
}
