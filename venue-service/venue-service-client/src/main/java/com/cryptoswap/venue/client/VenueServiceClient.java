package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;

public interface VenueServiceClient {

  VenueQuoteResponse quote(Asset send, Asset receive);

  FundingAddressResponse fundingAddress(Asset asset);
}
