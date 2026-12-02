package com.cryptoswap.venue.domain.withdrawal;

import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalSend;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalStatus;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalOrder;
import java.time.Instant;
import java.util.Optional;

// The Venue's withdrawals for our account. Every call throws VenueUnavailableException when the
// Venue gives no answer it can be sure of (a timeout, a 5xx, a rate limit, an unreadable answer), and
// VenueRefusedException when it refuses a request built from our configuration. The history is asked
// by the order's withdrawOrderId in a window anchored at firstAttemptAt, the first send's time.
public interface VenueWithdrawals {

  // Sends the withdrawal under its withdrawOrderId. Throws SendNotTakenException when the Venue
  // provably did not take it: a refusal given before it acts (a rate limit, our credentials or
  // permissions, a stale timestamp), or a connection never made.
  VenueWithdrawalSend send(WithdrawalOrder order);

  // The Venue's withdrawal ID for the order, or empty when its history has none.
  Optional<String> find(WithdrawalOrder order, Instant firstAttemptAt);

  // What the Venue's history says of an accepted withdrawal. An answer about this withdrawal alone
  // that cannot be used is Unusable, not an exception, so it counts against it and stops no others.
  VenueWithdrawalStatus status(WithdrawalOrder order, Instant firstAttemptAt);
}
