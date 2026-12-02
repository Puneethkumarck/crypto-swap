package com.cryptoswap.exchange.domain.estimate;

import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;

// The Venue's current terms, as venue-service quotes them. Throws VenueUnavailableException when the
// Venue gave no current answer, VenueServiceServerException when venue-service gave no answer or a
// 5xx, and an InternalException when venue-service refused the query or answered no usable quote.
public interface VenueTermsProvider {

  VenueTerms terms(Pair pair);
}
