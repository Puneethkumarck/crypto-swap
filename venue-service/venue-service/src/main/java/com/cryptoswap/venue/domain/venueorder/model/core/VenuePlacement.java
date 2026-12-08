package com.cryptoswap.venue.domain.venueorder.model.core;

import java.util.Objects;

public sealed interface VenuePlacement {

  record Placed(VenueFill fill) implements VenuePlacement {

    public Placed {
      Objects.requireNonNull(fill, "fill");
    }
  }

  record Rejected(String reason) implements VenuePlacement {

    public Rejected {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
