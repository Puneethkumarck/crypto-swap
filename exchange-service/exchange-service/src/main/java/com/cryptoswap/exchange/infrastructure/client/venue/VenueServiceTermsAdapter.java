package com.cryptoswap.exchange.infrastructure.client.venue;

import com.cryptoswap.exchange.domain.estimate.VenueTermsProvider;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceFailureException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.infrastructure.client.venue.mapper.VenueQuoteMapper;
import com.cryptoswap.venue.client.VenueServiceClient;
import com.cryptoswap.venue.client.VenueServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// The Venue's terms through venue-service-client. An unavailable Venue stays retryable (ADR-0019),
// every other failure of venue-service, and a quote the domain cannot use, is an internal failure.
@Component
@RequiredArgsConstructor
class VenueServiceTermsAdapter implements VenueTermsProvider {

  private final VenueServiceClient venueServiceClient;
  private final VenueQuoteMapper mapper;

  @Override
  public VenueTerms terms(Pair pair) {
    try {
      var quote = venueServiceClient.quote(mapper.toContract(pair.send()), mapper.toContract(pair.receive()));
      return mapper.toTerms(pair, quote);
    } catch (com.cryptoswap.venue.client.VenueUnavailableException e) {
      throw VenueUnavailableException.reported(e);
    } catch (VenueServiceException | IllegalArgumentException e) {
      throw VenueServiceFailureException.of(e);
    }
  }
}
