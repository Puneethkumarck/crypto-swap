package com.cryptoswap.venue.domain.venueorder.model.core;

import java.util.Objects;

// What the Venue answered about an order. Any other answer (unavailable, not taken, not yet final)
// is an exception, since the order may still fill or may not have been placed.
public sealed interface VenuePlacement {

  // The Venue reports the order final, filled in full, in part or not at all.
  record Placed(VenueFill fill) implements VenuePlacement {

    public Placed {
      Objects.requireNonNull(fill, "fill");
    }
  }

  // Nothing was placed: the Venue refused the order itself (its balance, a filter), reported it
  // REJECTED, or the amount was below one step of the market.
  record Rejected(String reason) implements VenuePlacement {

    public Rejected {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
