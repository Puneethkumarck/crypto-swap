package com.cryptoswap.exchange.domain.estimate;

import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Pricing;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// Turns the Venue's current terms and our Margin into a pair's limits and an Estimate. Each call asks
// venue-service once.
@Service
@RequiredArgsConstructor
public class Estimator {

  private final VenueTermsProvider venue;
  private final Margin margin;

  public Limits limits(Pair pair) {
    return pricing(pair).limits();
  }

  public Estimate estimate(Pair pair, EnteredAmount entered) {
    return pricing(pair).estimate(entered);
  }

  private Pricing pricing(Pair pair) {
    return new Pricing(venue.terms(pair), margin);
  }
}
