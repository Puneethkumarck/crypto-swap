package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;

// A Venue Order was asked for a transition its state machine does not declare. Retryable, as the
// Architecture standard has it: a change that arrives out of order may be allowed once another lands.
public class VenueOrderStateMachineException extends RuntimeException implements RetryableException {

  public VenueOrderStateMachineException(VenueOrder subject, VenueOrder.Status target) {
    super("Venue Order %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(),
      target));
  }
}
