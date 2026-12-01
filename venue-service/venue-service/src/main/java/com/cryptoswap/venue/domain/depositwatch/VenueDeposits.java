package com.cryptoswap.venue.domain.depositwatch;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.depositwatch.model.core.VenueDeposit;
import java.time.Instant;

// The Venue's deposit history. Throws VenueUnavailableException when the Venue gives no usable
// answer, and VenueRefusedException when it refuses our configuration.
public interface VenueDeposits {

  // The Venue's view of the deposit of the Asset in the transaction, swept on or after requestedAt.
  VenueDeposit deposit(Asset asset, String transactionHash, Instant requestedAt);
}
