package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.VenueQuoteResponse;

// A quote, or the Venue's unavailability; never a price standing in for an unavailable Venue.
public sealed interface QuoteResult {

  record Quoted(VenueQuoteResponse quote) implements QuoteResult {
  }

  record VenueUnavailable() implements QuoteResult {
  }
}
