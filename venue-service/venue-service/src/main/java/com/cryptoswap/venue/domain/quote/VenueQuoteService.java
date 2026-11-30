package com.cryptoswap.venue.domain.quote;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class VenueQuoteService {

  private final Venue venue;

  public VenueQuote quote(Pair pair) {
    var market = venue.market(pair);
    var withdrawalFee = venue.withdrawalFee(pair.receive());
    return VenueQuote.from(pair, market, withdrawalFee);
  }
}
