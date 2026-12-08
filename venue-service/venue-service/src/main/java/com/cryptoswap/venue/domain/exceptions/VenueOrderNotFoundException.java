package com.cryptoswap.venue.domain.exceptions;

import java.util.UUID;

public class VenueOrderNotFoundException extends RuntimeException {

  private VenueOrderNotFoundException(String message) {
    super(message);
  }

  public static VenueOrderNotFoundException of(UUID publicId) {
    return new VenueOrderNotFoundException("No Venue Order %s is recorded".formatted(publicId));
  }
}
