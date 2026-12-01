package com.cryptoswap.exchange.domain.estimate;

import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;

// The Venue's current terms, as venue-service quotes them. Throws VenueUnavailableException when the
// Venue gave no current answer and VenueServiceFailureException when venue-service failed otherwise.
public interface VenueTermsProvider {

  VenueTerms terms(Pair pair);
}
