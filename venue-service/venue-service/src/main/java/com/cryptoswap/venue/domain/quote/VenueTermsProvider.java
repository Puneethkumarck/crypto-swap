package com.cryptoswap.venue.domain.quote;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;

// The Venue's current terms. Each call throws VenueUnavailableException when the Venue gives no
// complete, current answer.
public interface VenueTermsProvider {

  // The market that trades the pair's two Assets, in whichever direction the Venue lists it.
  VenueMarket market(Pair pair);

  // The Venue's current fee for withdrawing the Asset on its network, in that Asset.
  CryptoAmount withdrawalFee(Asset asset);
}
