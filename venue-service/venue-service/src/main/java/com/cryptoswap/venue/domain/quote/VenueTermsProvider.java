package com.cryptoswap.venue.domain.quote;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;

public interface VenueTermsProvider {

  VenueMarket market(Pair pair);

  CryptoAmount withdrawalFee(Asset asset);
}
