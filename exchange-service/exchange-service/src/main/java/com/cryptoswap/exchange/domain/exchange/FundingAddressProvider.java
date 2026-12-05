package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;

// Where on the Venue an Asset is sent: the Venue's funding address on the Asset's own network, as venue-service reads
// it from the Venue at the time of the call (ADR-0002). One of the synchronous reads ADR-0024 lets an Activity make: a
// read with no side effects that must be fresh. Throws VenueUnavailableException or VenueServiceServerException when
// venue-service cannot answer, VenueServiceClientException when it refuses the call, and VenueServiceResponseException
// when its answer is for another Asset.
public interface FundingAddressProvider {

  String fundingAddressOf(Asset asset);
}
