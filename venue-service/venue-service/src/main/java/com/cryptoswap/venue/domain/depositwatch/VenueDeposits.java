package com.cryptoswap.venue.domain.depositwatch;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.depositwatch.model.core.VenueDeposit;
import java.time.Instant;

public interface VenueDeposits {

  VenueDeposit deposit(Asset asset, String transactionHash, Instant requestedAt);
}
