package com.cryptoswap.exchange.domain.estimate;

import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;

public interface VenueTermsProvider {

  VenueTerms terms(Pair pair);
}
