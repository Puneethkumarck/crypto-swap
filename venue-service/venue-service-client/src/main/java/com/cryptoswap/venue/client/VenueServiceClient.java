package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.Asset;

// What exchange-service asks venue-service. The call goes to an internal route with no credential,
// and the client reads only venue-service's base URL, application.clients.venue-service.url (ADR-0017).
public interface VenueServiceClient {

  // The quote, or VenueUnavailable when the Venue gave no complete, current answer. Throws
  // VenueServiceException when venue-service refused the query, could not be reached or gave an
  // answer that is not a quote.
  QuoteResult quote(Asset send, Asset receive);
}
