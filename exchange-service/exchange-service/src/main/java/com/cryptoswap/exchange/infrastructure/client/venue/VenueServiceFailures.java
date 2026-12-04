package com.cryptoswap.exchange.infrastructure.client.venue;

import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.client.VenueServiceException;
import java.util.function.Function;

// venue-service-client's failures as the domain's, for every venue-service adapter (ADR-0019: another crypto-swap
// service is treated as a vendor). No answer or a 5xx is retryable; a 4xx is a refusal; any other status is an answer
// the caller cannot use, which the adapter names.
final class VenueServiceFailures {

  private static final int SERVER_ERROR = 500;
  private static final int CLIENT_ERROR = 400;

  private VenueServiceFailures() {
  }

  // Status 0 is no answer at all. The query names what was asked, for a refusal's message.
  static RuntimeException translate(String query, VenueServiceException exception,
    Function<Throwable, RuntimeException> unusableAnswer) {
    var status = exception.status();
    if (status <= 0 || status >= SERVER_ERROR) {
      return VenueServiceServerException.of(status, exception);
    }
    if (status >= CLIENT_ERROR) {
      var error = exception.error();
      return VenueServiceClientException.refused(query, status, error.map(ApiError::code).orElse(null),
        error.map(ApiError::message).orElse(null), exception);
    }
    return unusableAnswer.apply(exception);
  }
}
