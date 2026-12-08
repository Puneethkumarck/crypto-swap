package com.cryptoswap.exchange.infrastructure.client.venue;

import com.cryptoswap.exchange.domain.estimate.VenueTermsProvider;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.infrastructure.client.venue.mapper.VenueQuoteMapper;
import com.cryptoswap.venue.client.VenueServiceClient;
import com.cryptoswap.venue.client.VenueServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class VenueServiceTermsAdapter implements VenueTermsProvider {

  private final VenueServiceClient venueServiceClient;
  private final VenueQuoteMapper mapper;

  @Override
  public VenueTerms terms(Pair pair) {
    com.cryptoswap.venue.api.model.VenueQuoteResponse quote;
    try {
      quote = venueServiceClient.quote(mapper.toRequest(pair.send()), mapper.toRequest(pair.receive()));
    } catch (com.cryptoswap.venue.client.VenueUnavailableException e) {
      throw VenueUnavailableException.reported(e);
    } catch (VenueServiceException e) {
      throw translate(e);
    }
    var quoted = new Pair(mapper.toDomain(quote.send()), mapper.toDomain(quote.receive()));
    if (!quoted.equals(pair)) {
      throw VenueServiceResponseException.otherPair(pair.toString(), quoted.toString());
    }
    try {
      return mapper.toDomain(pair, quote);
    } catch (IllegalArgumentException e) {
      throw VenueServiceResponseException.notAQuote(e);
    }
  }

  private static RuntimeException translate(VenueServiceException exception) {
    return VenueServiceFailures.translate("quote query", exception, VenueServiceResponseException::notAQuote);
  }
}
