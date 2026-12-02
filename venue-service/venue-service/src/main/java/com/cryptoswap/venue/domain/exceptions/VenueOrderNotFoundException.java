package com.cryptoswap.venue.domain.exceptions;

import java.util.UUID;

// A step of a Venue Order named one that is not recorded. An order is recorded before any step
// runs, so this is a fault of ours, and the request is dead-lettered.
public class VenueOrderNotFoundException extends RuntimeException {

  private VenueOrderNotFoundException(String message) {
    super(message);
  }

  public static VenueOrderNotFoundException of(UUID publicId) {
    return new VenueOrderNotFoundException("No Venue Order %s is recorded".formatted(publicId));
  }
}
