package com.cryptoswap.venue.domain.depositwatch.model.core;

import java.math.BigDecimal;

// What the Venue says of a swept deposit: not yet credited (not listed, or listed and not yet
// credited), or credited with the amount the Venue reports. Whether that amount is one of the
// watch's Asset is the domain's to decide.
public sealed interface VenueDeposit {

  record Pending() implements VenueDeposit {
  }

  record Credited(BigDecimal amount) implements VenueDeposit {
  }
}
