package com.cryptoswap.venue.domain.depositwatch.model.core;

import java.math.BigDecimal;

// What the Venue says of a swept deposit: not yet credited (not listed, or listed and not yet
// credited), credited with the amount the Venue reports, or an answer about this deposit we cannot
// use, which counts against its watch alone (ADR-0021). Whether a credited amount is one of the
// watch's Asset is the domain's to decide.
public sealed interface VenueDeposit {

  record Pending() implements VenueDeposit {
  }

  record Credited(BigDecimal amount) implements VenueDeposit {
  }

  record Unusable(String reason) implements VenueDeposit {
  }
}
