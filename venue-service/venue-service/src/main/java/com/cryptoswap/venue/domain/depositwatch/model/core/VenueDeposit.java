package com.cryptoswap.venue.domain.depositwatch.model.core;

import java.math.BigDecimal;

public sealed interface VenueDeposit {

  record Pending() implements VenueDeposit {
  }

  record Credited(BigDecimal amount) implements VenueDeposit {
  }

  record Unusable(String reason) implements VenueDeposit {
  }
}
