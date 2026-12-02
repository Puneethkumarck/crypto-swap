package com.cryptoswap.venue.domain.withdrawal.model.core;

import java.util.Objects;

// What the Venue answered to a send that says what became of it. Any other answer (unavailable, not
// taken, unclear) is an exception, since the withdrawal may or may not have been taken.
public sealed interface VenueWithdrawalSend {

  // The Venue took the withdrawal under its own withdrawal ID.
  record Accepted(String venueWithdrawalReference) implements VenueWithdrawalSend {

    public Accepted {
      Objects.requireNonNull(venueWithdrawalReference, "venueWithdrawalReference");
    }
  }

  // The Venue refused the withdrawal itself (400 with an error code that says it was not taken). On a
  // first send that is final; on a resend it may be the Venue refusing the repeated withdrawOrderId.
  record Refused(String reason) implements VenueWithdrawalSend {

    public Refused {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
