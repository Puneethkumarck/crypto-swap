package com.cryptoswap.exchange.infrastructure.client.venue;

import com.cryptoswap.exchange.domain.estimate.VenueTermsProvider;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.infrastructure.client.venue.mapper.VenueQuoteMapper;
import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.client.VenueServiceClient;
import com.cryptoswap.venue.client.VenueServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// The Venue's terms through venue-service-client, asked once per Guest query. venue-service already
// tries each Venue call three times within its 10 s quote budget, and venue-service-client reads for
// 13 s, so a retry here would only hold the Guest past exchange-service-client's read timeout.
// An unavailable Venue, and venue-service giving no answer or a 5xx, are retryable (ADR-0019: another
// crypto-swap service is treated as a vendor). venue-service failing otherwise is internal, a
// sanitised 500 to the Guest: a 4xx (our bug, as the Guest's input was checked before the query,
// ADR-0019), or an answer that is not a usable quote.
@Component
@RequiredArgsConstructor
class VenueServiceTermsAdapter implements VenueTermsProvider {

  private static final int SERVER_ERROR = 500;
  private static final int CLIENT_ERROR = 400;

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

  // Status 0 is no answer at all.
  private static RuntimeException translate(VenueServiceException exception) {
    var status = exception.status();
    if (status <= 0 || status >= SERVER_ERROR) {
      return VenueServiceServerException.of(status, exception);
    }
    if (status >= CLIENT_ERROR) {
      var error = exception.error();
      return VenueServiceClientException.refused(status, error.map(ApiError::code).orElse(null),
        error.map(ApiError::message).orElse(null), exception);
    }
    return VenueServiceResponseException.notAQuote(exception);
  }
}
