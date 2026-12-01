package com.cryptoswap.venue.domain.venueorder.model.core;

import java.util.Objects;

// What the Venue answered about an order. Any other answer (unavailable, refused for our
// configuration, not taken, not yet final) is an exception, since the order may still fill.
public sealed interface VenuePlacement {

  // The Venue reports the order final, filled in full, in part or not at all.
  record Placed(VenueFill fill) implements VenuePlacement {

    public Placed {
      Objects.requireNonNull(fill, "fill");
    }
  }

  // Nothing was placed: the Venue refused the order for a reason that is not about its client
  // order ID (a filter, a parameter), reported it REJECTED, or it was below one step of the market.
  record Rejected(String reason) implements VenuePlacement {

    public Rejected {
      Objects.requireNonNull(reason, "reason");
    }
  }

  // The Venue refused the order with an error that may be its refusal of a second order under a
  // client order ID it holds an open order for (Binance's -2010).
  record RejectedMaybeDuplicate(String reason) implements VenuePlacement {

    public RejectedMaybeDuplicate {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
