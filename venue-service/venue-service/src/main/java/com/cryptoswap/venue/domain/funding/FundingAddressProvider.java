package com.cryptoswap.venue.domain.funding;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.funding.model.core.FundingAddress;

// The Venue's deposit addresses. Throws VenueUnavailableException when the Venue gives no address
// a sweep could use, and VenueRefusedException when it refuses our configuration.
public interface FundingAddressProvider {

  FundingAddress fundingAddress(Asset asset);
}
