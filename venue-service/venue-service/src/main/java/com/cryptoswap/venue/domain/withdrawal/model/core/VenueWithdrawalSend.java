package com.cryptoswap.venue.domain.withdrawal.model.core;

import java.util.Objects;

public sealed interface VenueWithdrawalSend {

  record Accepted(String venueWithdrawalReference) implements VenueWithdrawalSend {

    public Accepted {
      Objects.requireNonNull(venueWithdrawalReference, "venueWithdrawalReference");
    }
  }

  record Refused(String reason) implements VenueWithdrawalSend {

    public Refused {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
