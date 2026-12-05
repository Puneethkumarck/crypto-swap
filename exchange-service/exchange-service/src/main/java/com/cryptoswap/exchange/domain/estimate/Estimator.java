package com.cryptoswap.exchange.domain.estimate;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.FreshQuote;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Pricing;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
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

  // The limits and, within them, the Estimate for sending the amount received, both from one read of the Venue's
  // terms (ADR-0024: the fresh Estimate before the sweep, #30 and #32). Both bounds are within.
  public FreshQuote quote(Pair pair, CryptoAmount received) {
    var pricing = pricing(pair);
    var limits = pricing.limits();
    if (received.isLessThan(limits.minimum()) || received.isGreaterThan(limits.maximum())) {
      return new FreshQuote(limits, null);
    }
    return new FreshQuote(limits, pricing.estimate(new EnteredAmount(Side.SEND, received)));
  }

  private Pricing pricing(Pair pair) {
    return new Pricing(venue.terms(pair), margin);
  }
}
