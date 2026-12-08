package com.cryptoswap.exchange.test.stubs.venue;

import com.cryptoswap.venue.api.model.VenueQuoteResponse;

public record QuoteQuery(String send, String receive) {

  public static final QuoteQuery BTC_ETH = new QuoteQuery("BTC", "ETH");

  public static QuoteQuery of(VenueQuoteResponse quote) {
    return new QuoteQuery(quote.send().name(), quote.receive().name());
  }
}
