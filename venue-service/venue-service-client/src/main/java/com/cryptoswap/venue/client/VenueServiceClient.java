package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;

// What exchange-service asks venue-service. The call goes to an internal route with no credential,
// and the client reads only venue-service's base URL, application.clients.venue-service.url (ADR-0017).
public interface VenueServiceClient {

  // The quote. Throws VenueUnavailableException when the Venue gave no complete, current answer,
  // which the caller may retry later (ADR-0019), and VenueServiceException when venue-service
  // refused the query, could not be reached or gave an answer that is not a quote.
  VenueQuoteResponse quote(Asset send, Asset receive);

  // Where on the Venue to sweep the Asset: the Venue's deposit address on the Asset's network. Throws
  // VenueUnavailableException and VenueServiceException as quote does.
  FundingAddressResponse fundingAddress(Asset asset);
}
